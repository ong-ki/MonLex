#!/usr/bin/env python3
"""Import modern Mon–Burmese vocabulary from Wikidata (CC0) into the MonLex dictionary JSON.
Items must have BOTH an `mnw` and a `my` label. To stay within the public SPARQL endpoint's
timeout, candidates are anchored on items that have a mnw.wikipedia.org sitelink.
Append-only; existing entries are never modified. Usage: python3 scripts/import_wikidata_mon.py [--dry-run]
"""
import json, re, sys, time, unicodedata
import requests

DICT = "app/src/main/dictionary/mon_burmese_dictionary.json"
ENDPOINT = "https://query.wikidata.org/sparql"
UA = "MonLexImport/1.0 (offline Mon-Burmese dictionary app; open-data import; python-requests)"
PAGE, DELAY = 1500, 3.0
S = requests.Session(); S.headers.update({"User-Agent": UA, "Accept": "application/sparql-results+json"})

# instance-of classes to exclude: humans, wikimedia pages, dates, creative works, events, settlements/admin units
EXCLUDE_CLASSES = {
    "Q5", "Q4167836", "Q11266439", "Q4167410", "Q13406463", "Q577", "Q3186692", "Q577", "Q14795564",
    "Q11424", "Q482994", "Q7366", "Q1983062", "Q21191270", "Q134556", "Q202444", "Q3305213", "Q16510064",
    "Q27020041", "Q1656682", "Q532", "Q5084", "Q486972", "Q1115575", "Q15284", "Q123705", "Q1637706",
    "Q747074", "Q484170", "Q6465", "Q515", "Q3957", "Q70208", "Q15324", "Q20871353", "Q24354", "Q15416",
    "Q7725634", "Q1002697", "Q5398426", "Q41298", "Q18127", "Q2088357", "Q17524420", "Q10648343",
}
BAD_CHARS = re.compile(r"[A-Za-z0-9\[\]\(\)\{\}<>:;|/\\_@#=+*&%$!?\"“”]|\d")
MYAN = re.compile(r"[\u1000-\u109F]")
NON_MY = re.compile(r"[^\u1000-\u109F \u200c\u200d\u2018\u2019\u104A\u104B,\.\-၊။]")

def norm(s):
    return unicodedata.normalize("NFC", s).replace("\u105A\u103A", "\u1004\u103A").strip()

def query(offset):
    q = f'''SELECT ?i ?m ?b
      (GROUP_CONCAT(DISTINCT STRAFTER(STR(?c), "entity/"); separator=",") AS ?cls)
      (SAMPLE(?g1) AS ?geo) (SAMPLE(?g2) AS ?bd) (SAMPLE(?g3) AS ?pub)
    WHERE {{
      {{ SELECT ?i ?m ?b WHERE {{
          ?s schema:about ?i ; schema:isPartOf <https://mnw.wikipedia.org/> .
          ?i rdfs:label ?m . FILTER(LANG(?m)="mnw")
          ?i rdfs:label ?b . FILTER(LANG(?b)="my") }} ORDER BY ?i LIMIT {PAGE} OFFSET {offset} }}
      OPTIONAL {{ ?i wdt:P31 ?c }}
      OPTIONAL {{ ?i wdt:P625 ?g1 }} OPTIONAL {{ ?i wdt:P569 ?g2 }} OPTIONAL {{ ?i wdt:P577 ?g3 }}
    }} GROUP BY ?i ?m ?b'''
    for attempt in range(4):
        time.sleep(DELAY)
        try:
            r = S.get(ENDPOINT, params={"query": q}, timeout=120)
            if r.status_code == 200: return r.json()["results"]["bindings"]
            print("HTTP", r.status_code, r.text[:400], file=sys.stderr)
        except Exception as e:
            print("retry:", e, file=sys.stderr)
        time.sleep(10 * (attempt + 1))
    raise SystemExit("Wikidata query failed")

def good_label(s, maxlen):
    return bool(s) and len(s) <= maxlen and MYAN.search(s) and not BAD_CHARS.search(s) and not NON_MY.search(s) \
        and not re.search(r"[၊။,\.]", s) and s.count(" ") <= 3 and s == s.strip() and not re.match(r"^[\u102B-\u103E\u1039]", s)

def main():
    dry = "--dry-run" in sys.argv
    raw = open(DICT, encoding="utf-8").read()
    existing = json.loads(raw)
    seen = {norm(e["monWord"]) for e in existing} | {norm(e["normalizedKey"]) for e in existing}
    letters = {e["letter"] for e in existing if e["letter"]}
    rej = {k: 0 for k in ("excluded_class", "geo_person_work", "bad_label", "same_label", "dup", "letter")}
    new, offset, total = [], 0, 0
    while True:
        rows = query(offset)
        total += len(rows)
        for r in rows:
            cls = set(filter(None, r.get("cls", {}).get("value", "").split(",")))
            if cls & EXCLUDE_CLASSES: rej["excluded_class"] += 1; continue
            if any(k in r for k in ("geo", "bd", "pub")): rej["geo_person_work"] += 1; continue
            mon, my = norm(r["m"]["value"]), norm(r["b"]["value"])
            if not good_label(mon, 40) or not good_label(my, 80): rej["bad_label"] += 1; continue
            if mon == my: rej["same_label"] += 1; continue
            if mon in seen: rej["dup"] += 1; continue
            if mon[0] not in letters: rej["letter"] += 1; continue
            seen.add(mon)
            qid = r["i"]["value"].rsplit("/", 1)[1]
            new.append({"id": f"wd-{len(new)+1:05d}", "monWord": mon, "normalizedKey": mon, "burmeseMeaning": my,
                        "partOfSpeech": "နာမ်", "exampleMon": "", "exampleBurmese": "", "category": "နာမ်",
                        "letter": mon[0], "verified": False, "notes": f"Wikidata (CC0) {qid}"})
        print(f"offset={offset} rows={len(rows)} new={len(new)}", file=sys.stderr)
        if len(rows) < PAGE and len(rows) == 0 or len(rows) == 0: break
        offset += PAGE
    print(f"existing={len(existing)} scanned={total} new={len(new)} rejected={rej}", file=sys.stderr)
    if dry or not new: return
    body = raw.rstrip(); assert body.endswith("]")
    add = ",\r\n".join(json.dumps(e, ensure_ascii=False, separators=(",", ":")) for e in new)
    with open(DICT, "w", encoding="utf-8", newline="") as f:
        f.write(body[:-1].rstrip() + ",\r\n" + add + "\r\n]\r\n")

if __name__ == "__main__":
    main()
