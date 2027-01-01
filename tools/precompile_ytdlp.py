#!/usr/bin/env python3
"""Precompile the bundled yt-dlp zipapp with .pyc files.

Why: app/src/main/res/raw/ytdlp is a zipapp (shebang + zip) with
~1047 .py files and no .pyc. youtubedl-android runs it with its
bundled Python on every probe/search/download, and zipimport cannot
write a bytecode cache inside a zip, so every invocation recompiles
the imported modules from source. Shipping legacy-layout .pyc files
beside the .py files inside the zip lets zipimport skip that compile.

Measured on the build host (Python 3.12, yt-dlp 2026.12.12):
`yt-dlp --version` median 0.997s (.py only) -> 0.364s (.py+.pyc),
at a size cost of 3.0 MB -> 8.5 MB for the zipapp. On a phone CPU
the saved compile time should be larger; the extra ~5.5 MB ships in
every ABI split. That trade-off is why this is an opt-in build step,
not wired into the default build.

CRITICAL correctness rule: .pyc magic must match the Python bundled
in youtubedl-android, or zipimport ignores the .pyc files (it falls
back to .py because we keep the sources — verified: a zipapp with
.py + bad-magic .pyc still runs, a .pyc-only one does not). A wrong
version therefore wastes ~5.5 MB but breaks nothing. Before using
--in-place, verify the bundled Python version from a built APK:
unzip libpython.zip.so from the APK and look at the
lib/python3.X/ directory name, or check the youtubedl-android
release notes for the pinned version (gradle/libs.versions.toml).
Public sources disagree for 0.18.1 (3.11 vs 3.12), so do not guess:
pass the verified version via --expect-python and run this script
with that exact Python (e.g. python3.11 tools/precompile_ytdlp.py
--expect-python 3.11 --in-place).

Usage:
  python3 tools/precompile_ytdlp.py [--input PATH] [--output PATH]
                                    [--in-place] [--expect-python X.Y]
Default input is app/src/main/res/raw/ytdlp; default output is
<input>.precompiled next to it. The result is verified by running
both the input and output zipapps with --version.
"""

import argparse
import importlib.util
import os
import py_compile
import subprocess
import sys
import tempfile
import zipfile

SHEBANG = b"#!/usr/bin/env python3\n"


def fail(message):
    print(f"error: {message}", file=sys.stderr)
    return 1


def run_version(path):
    result = subprocess.run(
        [sys.executable, path, "--version"],
        capture_output=True, text=True, timeout=120,
    )
    if result.returncode != 0:
        raise RuntimeError(f"{path} --version failed: {result.stderr.strip()}")
    return result.stdout.strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--input", default="app/src/main/res/raw/ytdlp")
    parser.add_argument("--output", default=None,
                        help="default: <input>.precompiled")
    parser.add_argument("--in-place", action="store_true",
                        help="overwrite the input zipapp with the result")
    parser.add_argument("--expect-python", default=None, metavar="X.Y",
                        help="verified bundled Python version; abort on mismatch")
    args = parser.parse_args()

    host = f"{sys.version_info.major}.{sys.version_info.minor}"
    if args.expect_python and args.expect_python != host:
        return fail(
            f"host Python is {host} but --expect-python is {args.expect_python}. "
            f"Run this script with python{args.expect_python} so the .pyc magic "
            "matches the Python bundled in youtubedl-android."
        )
    if not args.expect_python:
        print(
            f"warning: compiling with host Python {host} "
            f"(magic {importlib.util.MAGIC_NUMBER.hex()}). If the bundled "
            "Python differs, zipimport will ignore the .pyc files and the "
            "extra size is wasted. Verify the bundled version and pass "
            "--expect-python.",
            file=sys.stderr,
        )

    if not os.path.isfile(args.input):
        return fail(f"input not found: {args.input}")
    with open(args.input, "rb") as fh:
        head = fh.read(len(SHEBANG))
    if head != SHEBANG:
        return fail(f"{args.input} does not start with the expected shebang")

    output = args.input if args.in_place else (args.output or args.input + ".precompiled")
    tmp_output = output + ".tmp"

    with zipfile.ZipFile(args.input) as zin:
        infos = zin.infolist()
        names = [info.filename for info in infos]
        py_names = [n for n in names if n.endswith(".py")]
        existing_pyc = [n for n in names if n.endswith(".pyc")]
        print(f"input: {args.input} ({os.path.getsize(args.input)} bytes, "
              f"{len(names)} entries, {len(py_names)} .py, {len(existing_pyc)} .pyc)")

        with tempfile.TemporaryDirectory() as work:
            zin.extractall(work)
            compiled = 0
            for name in py_names:
                src = os.path.join(work, name)
                # Legacy layout (mod.pyc beside mod.py): that is what
                # zipimport looks for; __pycache__/*.cpython-*.pyc is
                # ignored inside a zip. Hash-based invalidation makes
                # the .pyc valid regardless of zip entry timestamps,
                # and a stale .pyc is rejected instead of executed.
                py_compile.compile(
                    src,
                    cfile=src[:-3] + ".pyc",
                    dfile=name,
                    invalidation_mode=py_compile.PycInvalidationMode.CHECKED_HASH,
                    quiet=1,
                )
                compiled += 1

            with open(tmp_output, "wb") as fh:
                fh.write(SHEBANG)
                with zipfile.ZipFile(fh, "w", zipfile.ZIP_DEFLATED,
                                     compresslevel=9) as zout:
                    for info in infos:
                        name = info.filename
                        if name.endswith(".pyc"):
                            continue  # replaced by the fresh compile below
                        data = open(os.path.join(work, name), "rb").read()
                        entry = zipfile.ZipInfo(name, date_time=info.date_time)
                        entry.compress_type = zipfile.ZIP_DEFLATED
                        entry.external_attr = info.external_attr
                        zout.writestr(entry, data)
                        if name.endswith(".py"):
                            pyc_name = name[:-3] + ".pyc"
                            pyc_data = open(
                                os.path.join(work, pyc_name), "rb").read()
                            pyc_entry = zipfile.ZipInfo(
                                pyc_name, date_time=info.date_time)
                            pyc_entry.compress_type = zipfile.ZIP_DEFLATED
                            pyc_entry.external_attr = info.external_attr
                            zout.writestr(pyc_entry, pyc_data)

    # Verify before replacing anything: same --version from both.
    try:
        before = run_version(args.input)
        after = run_version(tmp_output)
    except RuntimeError as exc:
        os.unlink(tmp_output)
        return fail(str(exc))
    if before != after:
        os.unlink(tmp_output)
        return fail(f"version mismatch: input {before!r} vs output {after!r}")

    os.replace(tmp_output, output)
    print(f"compiled {compiled} modules with Python {host}")
    print(f"output: {output} ({os.path.getsize(output)} bytes), "
          f"yt-dlp --version = {after} (verified with host Python)")
    print("note: on-device benefit requires the bundled Python to be "
          f"{host}; otherwise zipimport ignores the .pyc files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
