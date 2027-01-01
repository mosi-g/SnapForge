#!/usr/bin/env python3
"""SnapForge persistent yt-dlp engine (v10).

One long-lived Python process imports yt-dlp ONCE and then runs many
jobs, so link checks / searches / downloads no longer pay the Python
interpreter + yt-dlp import cost on every invocation (that cost is
what made every probe feel slow even after the .pyc precompile).

Protocol: newline-delimited JSON on stdin/stdout.
  in : {"id": "...", "argv": ["--dump-single-json", ..., "URL"]}
  out: {"type": "ready", "version": "..."}
       {"type": "progress", "id": "...", "percent": 42.0,
        "eta": 12, "line": "[download] 42.0% ..."}
       {"type": "done", "id": "...", "exit": 0,
        "out": "<captured stdout>", "err": "<captured stderr>"}

argv is exactly what the cold path would pass to the yt-dlp CLI
(same options, same order), and each job runs yt_dlp.main(argv)
in-process. That keeps behaviour identical to a fresh process for
options/extractors/postprocessors; only interpreter/import state is
shared. The Kotlin side recycles this process after a bounded number
of jobs / idle time and falls back to a cold process if it dies, so
any leaked global state has a bounded lifetime.

Usage: python engine_daemon.py /path/to/yt-dlp-zipapp
"""
import io
import json
import os
import re
import sys
import threading

REAL_STDOUT = sys.stdout
WRITE_LOCK = threading.Lock()

PROGRESS_RE = re.compile(
    r"\[download\]\s+(\d+(?:\.\d+)?)%"
    r"(?:\s+of\s+~?\s*[\d.]+\s*\w+)?"
    r"(?:\s+at\s+\S+)?"
    r"(?:\s+ETA\s+(\d+):(\d{2})(?::(\d{2}))?)?"
)


def emit(obj):
    line = json.dumps(obj, ensure_ascii=False)
    with WRITE_LOCK:
        REAL_STDOUT.write(line + "\n")
        REAL_STDOUT.flush()


class JobWriter(io.TextIOBase):
    """Captures one job's stdout/stderr, streaming progress lines out.

    yt-dlp writes download progress with \\r or (with --newline, which
    SnapForge passes) \\n. Either way we split on both, emit a
    progress event for "[download] NN%" lines and buffer everything
    else verbatim so the caller gets the same out/err a cold process
    would have produced.
    """

    def __init__(self, job_id):
        self.job_id = job_id
        self._text = io.StringIO()
        self._pending = ""
        # yt-dlp sometimes writes encoded bytes to sys.stdout.buffer
        # (utils.write_string); give it a bytes sink that decodes back
        # into this writer instead of crashing the job.
        outer = self

        class _BytesSink(io.RawIOBase):
            def writable(self):
                return True

            def write(self, data):
                outer.write(bytes(data).decode("utf-8", "ignore"))
                return len(data)

        self.buffer = _BytesSink()

    @property
    def encoding(self):
        return "utf-8"

    def writable(self):
        return True

    def write(self, text):
        if not text:
            return 0
        self._text.write(text)
        self._pending += text
        while True:
            cut = -1
            for sep in ("\n", "\r"):
                idx = self._pending.find(sep)
                if idx >= 0 and (cut < 0 or idx < cut):
                    cut = idx
            if cut < 0:
                break
            line, self._pending = self._pending[:cut], self._pending[cut + 1:]
            self._maybe_progress(line)
        return len(text)

    def flush(self):
        pass

    def _maybe_progress(self, line):
        match = PROGRESS_RE.search(line)
        if not match:
            return
        percent = float(match.group(1))
        eta = -1
        if match.group(2) is not None:
            if match.group(4) is not None:  # H:MM:SS
                eta = int(match.group(2)) * 3600 + int(match.group(3)) * 60 + int(match.group(4))
            else:  # MM:SS
                eta = int(match.group(2)) * 60 + int(match.group(3))
        emit({
            "type": "progress",
            "id": self.job_id,
            "percent": percent,
            "eta": eta,
            "line": line.strip(),
        })

    def text(self):
        if self._pending:
            self._maybe_progress(self._pending)
            self._pending = ""
        return self._text.getvalue()


def run_job(yt_dlp, job):
    job_id = str(job.get("id", ""))
    argv = [str(a) for a in job.get("argv", [])]
    out_writer = JobWriter(job_id)
    err_writer = JobWriter(job_id)
    old_stdout, old_stderr, old_argv = sys.stdout, sys.stderr, sys.argv
    exit_code = 0
    try:
        sys.stdout = out_writer
        sys.stderr = err_writer
        sys.argv = ["yt-dlp"] + argv
        try:
            yt_dlp.main(argv)
        except SystemExit as exc:
            code = exc.code
            if code is None:
                exit_code = 0
            elif isinstance(code, int):
                exit_code = code
            else:
                # _exit("ERROR: ...") style: message + failure.
                err_writer.write(str(code) + "\n")
                exit_code = 1
        except BaseException as exc:  # noqa: BLE001 - report, don't die
            import traceback
            err_writer.write("".join(traceback.format_exception(exc)))
            exit_code = 1
    finally:
        sys.stdout, sys.stderr, sys.argv = old_stdout, old_stderr, old_argv
    emit({
        "type": "done",
        "id": job_id,
        "exit": exit_code,
        "out": out_writer.text(),
        "err": err_writer.text(),
    })


def main():
    if len(sys.argv) < 2:
        emit({"type": "fatal", "error": "usage: engine_daemon.py <yt-dlp zipapp path>"})
        return 2
    zipapp = sys.argv[1]
    sys.path.insert(0, zipapp)
    # Keep yt-dlp from trying to load user config/plugins from HOME;
    # the cold path relies on explicit options only. (--ignore-config
    # is also added by the Kotlin side, belt and braces.)
    os.environ.setdefault("YTDLP_NO_PLUGINS", "1")
    try:
        import yt_dlp
        from yt_dlp.version import __version__ as version
    except BaseException as exc:  # noqa: BLE001
        emit({"type": "fatal", "error": "import yt_dlp failed: %r" % (exc,)})
        return 3
    emit({"type": "ready", "version": version, "pid": os.getpid()})
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            job = json.loads(line)
        except ValueError:
            continue
        if job.get("type") == "shutdown":
            break
        if job.get("type") == "ping":
            emit({"type": "pong", "id": str(job.get("id", ""))})
            continue
        run_job(yt_dlp, job)
    return 0


if __name__ == "__main__":
    sys.exit(main())
