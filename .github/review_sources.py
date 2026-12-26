"""مراجعة متجر قبل إضافته: robots.txt، مقاطع الشروط التي تخص الجمع الآلي، وروابط الأقسام وعدد الأسعار.
طلبات قليلة ومتباعدة وبهوية التطبيق الصريحة. القرار النهائي بشري ويُكتب في docs/SITES.md."""
import base64, gzip, re, sys, time, html, urllib.request, urllib.parse as up, urllib.robotparser as rp
UA = "DZMarketIntelligence/1.0 (personal market research app)"
LEGAL = re.compile(r"condition|cgv|cgu|mentions|legal|terms|شروط", re.I)
RULE = re.compile(r"robot|scrap|crawl|extraction|extraire|automati[sq]|aspir(er|ation) d|base de donn|reprodu|représent|propriété intel|bots?\b|آلي", re.I)
CAT = re.compile(r"categor|collection|rubrique|boutique|shop|/c/", re.I)
PRICE = re.compile(r"\d[\d\s.,\u00a0\u202f]*(?:DA|DZD|د\.ج|دج)\b|(?:DA|DZD|د\.ج|دج)[\s\u00a0]*\d", re.I)

def get(u):
    with urllib.request.urlopen(urllib.request.Request(u, headers={"User-Agent": UA, "Accept-Language": "fr,ar;q=0.8"}), timeout=30) as r:
        return r.status, r.geturl(), r.read(3_000_000).decode("utf-8", "replace")
def text(h): return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", re.sub(r"(?is)<(script|style).*?</\1>", " ", h))))
def links(h, base):
    for m in re.finditer(r'(?is)<a\b[^>]*href=["\']([^"\']+)["\'][^>]*>(.*?)</a>', h):
        yield up.urljoin(base, html.unescape(m[1])).split("#")[0], text(m[2]).strip()[:40]

def raw(arg):
    """raw:رابط||تعبير: مقطع HTML حول كل تطابق، لمعرفة بنية صفحة قبل كتابة قارئها."""
    u, pat = arg[4:].split("||", 1); time.sleep(2); _, _, h = get(u); print("RAW", u, len(h))
    for m in list(re.finditer(pat, h))[:4]: print("   >", re.sub(r"\s+", " ", h[max(0, m.start() - 500):m.end() + 900]))

def dump(u):
    """dump:رابط: الصفحة مضغوطة في السجل لتجربة المستخرج عليها محلياً."""
    time.sleep(2); _, _, h = get(u); b = base64.b64encode(gzip.compress(h.encode())).decode()
    print("BEGIN_PAGE", u); [print(b[i:i + 4000]) for i in range(0, len(b), 4000)]; print("END_PAGE")

for site in sys.argv[1:]:
    if site.startswith("dump:"):
        try: dump(site[5:])
        except Exception as e: print("ERROR", type(e).__name__, e)
        continue
    if site.startswith("raw:"):
        try: raw(site)
        except Exception as e: print("ERROR", type(e).__name__, e)
        continue
    print(f"\n===== {site}")
    try:
        rob = rp.RobotFileParser()
        try:
            s, _, body = get(up.urljoin(site, "/robots.txt")); rob.parse(body.splitlines())
            print("ROBOTS", s, "|", " ; ".join(l.strip() for l in body.splitlines() if re.match(r"(?i)\s*(user-agent|disallow|allow|crawl-delay)", l))[:700])
        except Exception as e: rob.parse([]); print("ROBOTS none:", e)
        if not rob.can_fetch(UA, site): print("robots forbids this page"); continue
        time.sleep(2); s, final, h = get(site); t = text(h)
        print("PAGE", s, final, "chars", len(t), "prices", len(PRICE.findall(t)))
        host = up.urlparse(final).netloc
        seen = {}
        for u, n in links(h, final):
            if up.urlparse(u).netloc == host: seen.setdefault(u, n)
        print("CATS", " | ".join(f"{n} {u.split(host, 1)[1]}" for u, n in seen.items() if CAT.search(u.split(host, 1)[1]))[:1300])
        legal = [u for u, n in seen.items() if LEGAL.search(up.unquote(u)) or LEGAL.search(n)][:3]
        print("LEGAL", legal)
        for u in legal:
            if not rob.can_fetch(UA, u): print("  robots forbids", u); continue
            time.sleep(2)
            try: s, _, lh = get(u)
            except Exception as e: print("  ", u, e); continue
            lt = text(lh); print("  ", s, u, "chars", len(lt))
            for x in re.split(r"(?<=[.;!?])\s", lt):
                if RULE.search(x): print("     *", x[-700:])
    except Exception as e: print("ERROR", type(e).__name__, e)
