"""Build output -> production client mods folder.

The production environment is the modpack client at
``E:\\机械动力魔法大冒险\\.minecraft\\versions\\hkx``. If that client is running,
deployment is skipped so the jar is never replaced while the JVM has it open.

Usage:
    python script/deploy.py             # deploy if the client is not running
    python script/deploy.py --dry-run   # report only
    python script/deploy.py --force     # deploy even if detection says it is running
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BUILD_LIBS = ROOT / "build" / "libs"
MODS = Path(r"E:\机械动力魔法大冒险\.minecraft\versions\hkx\mods")

MOD_ID = "goldenparadigm"
PRODUCTION_MARKERS = (r"versions\hkx", "versions/hkx", "hkx.jar")
PATTERNS = (f"{MOD_ID}-*.jar", f"*{MOD_ID}*.jar", f"*{MOD_ID}*.jar.disabled")


def source_jar() -> Path | None:
    """Load the newest non-source build output."""
    candidates = sorted(
        (path for path in BUILD_LIBS.glob(f"{MOD_ID}-*.jar")
         if "sources" not in path.name and "javadoc" not in path.name),
        key=lambda path: path.stat().st_mtime,
        reverse=True)
    return candidates[0] if candidates else None


def mod_id_of(jar: Path) -> str | None:
    """Read the modId declared by a jar, or None if it cannot be read."""
    try:
        with zipfile.ZipFile(jar) as archive:
            for entry in ("META-INF/neoforge.mods.toml", "META-INF/mods.toml"):
                if entry not in archive.namelist():
                    continue
                text = archive.read(entry).decode("utf-8", "replace")
                for line in text.splitlines():
                    match = re.match(r'\s*modId\s*=\s*["\']([^"\']+)["\']', line)
                    if match and match.group(1) == MOD_ID:
                        return MOD_ID
    except (OSError, zipfile.BadZipFile):
        return None
    return None


def _running_via_powershell() -> bool:
    script = (
        "Get-CimInstance Win32_Process -Filter \"Name='java.exe' OR Name='javaw.exe'\" | "
        "Where-Object { $_.CommandLine -like '*versions\\hkx*' "
        "-or $_.CommandLine -like '*hkx.jar*' } | "
        "Select-Object -First 1 -ExpandProperty ProcessId"
    )
    try:
        result = subprocess.run(
            ["powershell", "-NoProfile", "-NonInteractive", "-Command", script],
            capture_output=True, text=True, timeout=15)
        if result.returncode != 0:
            return True
        return bool(result.stdout.strip())
    except (OSError, subprocess.TimeoutExpired):
        return True


def production_running() -> bool:
    """Whether the production modpack's Java client is currently running."""
    try:
        import psutil
    except ImportError:
        return _running_via_powershell()

    for process in psutil.process_iter(["name", "cmdline"]):
        try:
            name = (process.info.get("name") or "").lower()
            if name not in ("java.exe", "javaw.exe"):
                continue
            command = " ".join(process.info.get("cmdline") or [])
            if any(marker in command for marker in PRODUCTION_MARKERS):
                return True
        except (psutil.NoSuchProcess, psutil.AccessDenied):
            continue
    return False


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Deploy GoldenParadigm to the production client")
    parser.add_argument("--dry-run", action="store_true", help="report without changing files")
    parser.add_argument("--force", action="store_true", help="deploy even if the client is running")
    parser.add_argument("--mods", type=Path, default=MODS, help="target mods directory")
    args = parser.parse_args(argv)

    source = source_jar()
    if source is None:
        print(f"missing build output: no {MOD_ID}-*.jar under {BUILD_LIBS}")
        return 1
    if not args.mods.is_dir():
        print(f"missing production mods directory: {args.mods}")
        return 1

    if production_running() and not args.force:
        print("production client is running; skipping deploy "
              "(close it and rerun, or use --force)")
        return 0

    present = sorted({path for pattern in PATTERNS for path in args.mods.glob(pattern)})
    foreign = [path for path in present if mod_id_of(path) != MOD_ID]
    ours = [path for path in present if mod_id_of(path) == MOD_ID]

    print(f"found {len(ours)} {MOD_ID} jar(s):")
    for jar in ours:
        print(f"  {jar.name}  ({jar.stat().st_size} bytes)")
    for jar in foreign:
        print(f"  skipping {jar.name}: different modId")

    if args.dry_run:
        print(f"\nwould remove {len(ours)} and copy {source.name}")
        return 0

    for jar in ours:
        try:
            jar.unlink()
            print(f"removed {jar.name}")
        except OSError as error:
            print(f"failed to remove {jar.name}: {error}")
            return 1

    target = args.mods / source.name
    try:
        shutil.copy2(source, target)
    except OSError as error:
        print(f"failed to copy {source.name}: {error}")
        return 1
    print(f"copied {source.name} ({target.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
