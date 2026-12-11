"""Build the static portal using the same public project settings as the APK."""
import json
import shutil
import sys
from pathlib import Path
from urllib.parse import urlsplit

root = Path(__file__).resolve().parent.parent
config = dict(line.split("=", 1) for line in (root / "config/backend.properties").read_text().splitlines() if line and not line.startswith("#") and "=" in line)
url = config["MEYOUWW_SUPABASE_URL"].rstrip("/")
key = config["MEYOUWW_SUPABASE_PUBLISHABLE_KEY"]
if urlsplit(url).scheme != "https" or not key.startswith("sb_publishable_"):
    raise SystemExit("Expected a Supabase HTTPS URL and a public client key")
output = Path(sys.argv[1])
shutil.copytree(root / "privacy-site", output, dirs_exist_ok=True)
script = output / "privacy/portal.js"
script.write_text(script.read_text().replace("'__PUBLIC_URL__'", json.dumps(url)).replace("'__PUBLIC_KEY__'", json.dumps(key)))
