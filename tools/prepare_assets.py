# -*- coding: utf-8 -*-
"""تجهيز أصول التطبيق بالكامل قبل البناء — خطوة واحدة إلزامية قبل gradlew.

يقوم بـ:
  1) استنساخ مستودع الموضوعات الرسمي dev-ee-app/bac-dz (استنساخ ضحل)
  2) توليد app/src/main/assets/content.json من شجرة الملفات الحقيقية
  3) نسخ كل ملفات PDF (الموضوع + التصحيح) إلى app/src/main/assets/pdfs/
     باسم <examId>_exam.pdf / <examId>_solution.pdf
  4) تنزيل الملفات الثنائية المطلوبة للبناء:
     - خط MaterialIcons إلى app/src/main/assets/fonts/
     - gradle-wrapper.jar إلى gradle/wrapper/

الاستخدام:  python3 tools/prepare_assets.py
"""
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.parse
import urllib.request
from collections import OrderedDict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
OUT_PDFS = os.path.join(ASSETS, "pdfs")
OUT_CONTENT = os.path.join(ASSETS, "content.json")
OUT_FONTS = os.path.join(ASSETS, "fonts")
UPSTREAM = "dev-ee-app/bac-dz"
BRANCH = "main"
CLONE_DIR = "/tmp/bac-dz"

# ---------------------------------------------------------------- الخط والأصول الثنائية
BINARIES = [
    (os.path.join(OUT_FONTS, "MaterialIcons-Regular.ttf"),
     "https://raw.githubusercontent.com/google/material-design-icons/master/font/MaterialIcons-Regular.ttf"),
    (os.path.join(ROOT, "gradle", "wrapper", "gradle-wrapper.jar"),
     "https://raw.githubusercontent.com/gradle/gradle/v8.13.0/gradle/wrapper/gradle-wrapper.jar"),
]

def fetch_binaries():
    for dest, url in BINARIES:
        if os.path.exists(dest) and os.path.getsize(dest) > 0:
            print("موجود مسبقاً:", os.path.relpath(dest, ROOT))
            continue
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        print("تنزيل:", url)
        urllib.request.urlretrieve(url, dest)
        print("  ->", os.path.relpath(dest, ROOT), os.path.getsize(dest), "بايت")

# ---------------------------------------------------------------- خرائط الشعب والمواد
STREAM_MAP = {
    "علوم تجريبية": ("sc_exp", "علوم تجريبية", "#0E9F6E", "science"),
    "رياضيات": ("math", "رياضيات", "#1E5AF0", "calculate"),
    "تقني رياضي": ("tech_math", "تقني رياضي", "#7C3AED", "engineering"),
    "تسيير واقتصاد": ("gestion", "تسيير واقتصاد", "#D97706", "business_center"),
    "آداب وفلسفة": ("lettres", "آداب وفلسفة", "#DC2626", "menu_book"),
    "لغات أجنبية": ("langues", "لغات أجنبية", "#0891B2", "language"),
}
STREAM_ORDER = ["sc_exp", "math", "tech_math", "gestion", "lettres", "langues"]

SUBJECTS = [
    ("علوم الطبيعة والحياة", "svt", "علوم الطبيعة والحياة", "biotech"),
    ("العلوم الطبيعية", "svt", "علوم الطبيعة والحياة", "biotech"),
    ("هندسة الطرائق", "tech_proc", "هندسة الطرائق", "precision_manufacturing"),
    ("الهندسة المدنية", "tech_civil", "الهندسة المدنية", "construction"),
    ("الهندسة الكهربائية", "tech_elec", "الهندسة الكهربائية", "electrical_services"),
    ("الهندسة الميكانيكية", "tech_mech", "الهندسة الميكانيكية", "settings"),
    ("التكنولوجيا", "tech", "التكنولوجيا", "engineering"),
    ("اللغة الأمازيغية", "amazigh", "اللغة الأمازيغية", "translate"),
    ("العلوم الإسلامية", "islam", "العلوم الإسلامية", "mosque"),
    ("التاريخ والجغرافيا", "hist", "التاريخ والجغرافيا", "map"),
    ("التاريخ و الجغرافيا", "hist", "التاريخ والجغرافيا", "map"),
    ("اللغة العربية", "arab", "اللغة العربية", "menu_book"),
    ("اللغة الفرنسية", "fr", "اللغة الفرنسية", "language"),
    ("اللغة الإنجليزية", "en", "اللغة الإنجليزية", "language"),
    ("اللغة الألمانية", "de", "اللغة الألمانية", "language"),
    ("اللغة الإسبانية", "es", "اللغة الإسبانية", "language"),
    ("اللغة الإيطالية", "it", "اللغة الإيطالية", "language"),
    ("الاقتصاد والمناجمنت", "eco", "الاقتصاد والمناجمنت", "trending_up"),
    ("التسيير المحاسبي", "compta", "التسيير المحاسبي والمالي", "account_balance"),
    ("الفيزياء", "phys", "الفيزياء", "bolt"),
    ("الفلسفة", "philo", "الفلسفة", "psychology"),
    ("الرياضيات", "math", "الرياضيات", "calculate"),
    ("القانون", "law", "القانون", "gavel"),
    ("المعلوماتية", "info", "المعلوماتية", "computer"),
    ("الإعلام الآلي", "info", "الإعلام الآلي", "computer"),
]

def norm(s):
    s = s.replace("_", " ").replace("-", " ")
    s = re.sub(r"\s+", " ", s).strip()
    for h in "أإآ":
        s = s.replace(h, "ا")
    return s.replace(" ", "")

def detect_subject(name):
    n = norm(name)
    for label, key, disp, icon in SUBJECTS:
        if norm(label) in n:
            return key, disp, icon
    return None

def detect_stream(folder):
    for label, (sid, disp, color, icon) in STREAM_MAP.items():
        if label in folder:
            return sid, disp, color, icon
    return None

# ---------------------------------------------------------------- استنساخ المستودع
def clone_upstream():
    if os.path.isdir(os.path.join(CLONE_DIR, ".git")):
        print("المستودع مستنسخ مسبقاً في", CLONE_DIR)
        return
    print("استنساخ", UPSTREAM, "...")
    subprocess.run(["git", "clone", "--depth", "1",
                    "https://github.com/%s.git" % UPSTREAM, CLONE_DIR], check=True)

def repo_files():
    out = subprocess.run(
        ["git", "-C", CLONE_DIR, "-c", "core.quotepath=off", "ls-files"],
        capture_output=True, check=True, text=True, encoding="utf-8")
    return [l.rstrip("\n") for l in out.stdout.splitlines() if l.strip()]

# ---------------------------------------------------------------- توليد content.json
def generate_content(paths):
    exams, streams_used, subjects_used, unmatched = OrderedDict(), OrderedDict(), OrderedDict(), []
    for path in paths:
        if not path.lower().endswith(".pdf"):
            continue
        parts = path.split("/")
        if len(parts) < 5 or parts[1] != "pdfs":
            unmatched.append(("PATH", path)); continue
        year_folder, stream_folder, fname = parts[2], parts[3], parts[-1]

        st = detect_stream(stream_folder)
        if not st:
            unmatched.append(("STREAM", path)); continue
        sid, sdisp, scolor, sicon = st

        subj = detect_subject(fname)
        if not subj:
            unmatched.append(("SUBJ", path)); continue
        skey, sdisp2, sicon2 = subj

        m = re.search(r"بكالوريا\s*(\d{4})", fname)
        year = int(m.group(1)) if m else int(year_folder)

        is_corr = fname.endswith("_correction.pdf")
        raw = "https://raw.githubusercontent.com/%s/%s/%s" % (
            UPSTREAM, BRANCH, "/".join(urllib.parse.quote(p) for p in path.split("/")))

        streams_used[sid] = (sdisp, scolor, sicon)
        subjects_used[(sid, skey)] = (sdisp2, sicon2)

        eid = "%s-%s-%d-main" % (sid, skey, year)
        e = exams.setdefault(eid, {
            "id": eid, "year": year, "session": "عادية",
            "streamId": sid, "subjectId": skey, "pdfUrl": "", "solutionUrl": ""})
        if is_corr:
            e["solutionUrl"] = raw
        else:
            e["pdfUrl"] = raw

    content = OrderedDict()
    content["app"] = {"name": "بكالوريا الجزائر", "contentVersion": 4,
                      "updated": "2026-12-03", "source": "github:%s@%s" % (UPSTREAM, BRANCH)}
    content["streams"] = [
        {"id": sid, "name": d, "emoji": "", "icon": i, "color": c}
        for sid in STREAM_ORDER if sid in streams_used
        for (d, c, i) in [streams_used[sid]]]
    content["subjects"] = [
        {"id": skey, "streamId": sid, "name": d, "emoji": "", "icon": i}
        for (sid, skey), (d, i) in subjects_used.items()]
    content["exams"] = list(exams.values())

    os.makedirs(ASSETS, exist_ok=True)
    with open(OUT_CONTENT, "w", encoding="utf-8") as f:
        json.dump(content, f, ensure_ascii=False, indent=1)

    print("streams:", len(content["streams"]),
          "subjects:", len(content["subjects"]),
          "exams:", len(content["exams"]))
    print("unmatched:", len(unmatched))
    for u in unmatched[:10]:
        print("  !!", u)
    return content

# ---------------------------------------------------------------- نسخ ملفات PDF
def copy_pdfs(content):
    os.makedirs(OUT_PDFS, exist_ok=True)
    copied, missing, total = 0, [], 0
    for e in content["exams"]:
        if e.get("year", 0) < 2018:
            continue
        for key, suffix in (("pdfUrl", "_exam.pdf"), ("solutionUrl", "_solution.pdf")):
            url = e.get(key) or ""
            if not url:
                continue
            dest = os.path.join(OUT_PDFS, e["id"] + suffix)
            if os.path.exists(dest) and os.path.getsize(dest) > 0:
                copied += 1; total += os.path.getsize(dest); continue
            prefix = "https://raw.githubusercontent.com/%s/%s/" % (UPSTREAM, BRANCH)
            rel = urllib.parse.unquote(url[len(prefix):])
            src = os.path.join(CLONE_DIR, rel)
            if not os.path.exists(src):
                missing.append(e["id"] + suffix); continue
            shutil.copyfile(src, dest)
            copied += 1; total += os.path.getsize(dest)
    print("ملفات PDF المضمّنة: %d — الحجم الكلي: %.1f MB" % (copied, total / 1048576))
    print("ناقص:", len(missing))
    for m in missing[:10]:
        print("  MISS:", m)
    return copied, missing

# ---------------------------------------------------------------- الرئيسية
if __name__ == "__main__":
    fetch_binaries()
    clone_upstream()
    content = generate_content(repo_files())
    copied, missing = copy_pdfs(content)
    exams = [e for e in content["exams"] if e.get("year", 0) >= 2018]
    no_exam = [e["id"] for e in exams
               if not os.path.exists(os.path.join(OUT_PDFS, e["id"] + "_exam.pdf"))]
    print("امتحانات بلا ملف موضوع مضمّن:", len(no_exam), no_exam[:5])
    if missing or no_exam:
        print("تنبيه: بعض الملفات ناقصة — راجع الرسائل أعلاه")
        sys.exit(2)
    print("تم تجهيز الأصول بالكامل.")
