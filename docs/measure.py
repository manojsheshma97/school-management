"""Times the pages people open most, signed in as each kind of person. Start the app first.

Run: python3 docs/measure.py      (prints milliseconds: the middle one, and the slowest in 100)
"""
import re
import time
import urllib.parse
import urllib.request
from http.cookiejar import CookieJar

SITE, PASSWORD, TIMES = "http://localhost:8096", "sunrise-demo", 200
PAGES = [("teacher", "/class", "Teacher: attendance"), ("teacher", "/class/marks", "Teacher: marks"), ("parent", "/family", "Parent: a child's record"),
         ("office", "/office", "Office: overview"), ("office", "/office/students", "Office: students"), ("student", "/notices", "Everyone: notices")]


def signed_in(name):
    web = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(CookieJar()))
    token = re.search(r'name="_csrf"[^>]*value="([^"]+)"', web.open(SITE + "/login").read().decode()).group(1)
    began = time.perf_counter()
    reply = web.open(SITE + "/login", urllib.parse.urlencode({"username": name, "password": PASSWORD, "_csrf": token}).encode())
    assert "/login" not in reply.url, name + " could not sign in"
    return web, (time.perf_counter() - began) * 1000


for name, path, label in PAGES:
    web, sign_in = signed_in(name)
    took = []
    for i in range(TIMES + 50):
        began = time.perf_counter()
        web.open(SITE + path).read()
        took.append((time.perf_counter() - began) * 1000)
    took = sorted(took[50:])  # the first ones warm the app up
    print(f"{label:26} {took[TIMES // 2]:6.1f} {took[int(TIMES * .99)]:6.1f}    sign-in {sign_in:.0f}")
