#!/usr/bin/env python3
"""Writes the AltStore / SideStore source that lists the latest iOS build.

Usage: altstore_source.py <version> <build> <ipa-url> <ipa-size> <repo>
The source is published as a release asset, so its stable address is
https://github.com/<repo>/releases/download/altstore/altstore-source.json
"""
import datetime
import json
import pathlib
import sys

version, build, ipa_url, size, repo = sys.argv[1:6]
notes = (pathlib.Path(__file__).resolve().parent.parent / "release-notes.md").read_text(encoding="utf-8").strip()
privacy = {
    "NSMicrophoneUsageDescription": "برای تمرین تلفظ و گفت‌وگو، صدای تو ضبط و تحلیل می‌شود.",
    "NSSpeechRecognitionUsageDescription": "برای اینکه بفهمیم چه گفتی و تلفظت را بسنجیم، گفتار تو به متن تبدیل می‌شود.",
}
source = {
    "name": "Cap TEF",
    "identifier": "app.captef.source",
    "subtitle": "French from zero to TEF Canada",
    "website": f"https://github.com/{repo}",
    "apps": [{
        "name": "Cap TEF",
        "bundleIdentifier": "app.captef",
        "developerName": "Cap TEF",
        "subtitle": "فرانسه از صفر تا TEF Canada",
        "localizedDescription": "مسیر کامل A1 تا B2 در جلسه‌های ۵ دقیقه‌ای، مرور هوشمند، شنیداری، تلفظ و شبیه‌ساز TEF Canada.",
        "iconURL": f"https://raw.githubusercontent.com/{repo}/HEAD/iosApp/icon.png",
        "tintColor": "#2B4ACB",
        "category": "education",
        "versions": [{
            "version": version,
            "buildVersion": build,
            "date": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "localizedDescription": notes,
            "downloadURL": ipa_url,
            "size": int(size),
            "minOSVersion": "15.0",
        }],
        "appPermissions": {"entitlements": [], "privacy": privacy},
    }],
    "news": [],
}
json.dump(source, sys.stdout, ensure_ascii=False, indent=2)
