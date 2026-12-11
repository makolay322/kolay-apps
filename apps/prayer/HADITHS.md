# Hadith data

`src/main/assets/hadiths.json` holds 503 hadiths from Sahih al-Bukhari, Sahih Muslim and Jami at-Tirmidhi.

Format: a JSON array of

    {"id":"bukhari:6018","topics":["kindness"],"ar":"…",
     "t":{"tr":"…","en":"…","de":"…","es":"…","fr":"…","pt-BR":"…","ru":"…","id":"…","hi":"…","zh-CN":"…","ja":"…"}}

`id` is `bukhari:`, `muslim:` or `tirmidhi:` followed by the hadith number.
`t` has no `ar` key: with the Arabic UI language (or when the user shows the original) the app displays `ar`.
Topics: general repentance fasting ramadan night_prayer qadr dua salawat charity hajj_arafah eid ashura
friday quran parents kindness.

Sources and attribution:
- Arabic text: fawazahmed0/hadith-api (Unlicense).
- Translations into 11 languages are AI-generated from the Arabic text; the app labels them as such
  (the note is not shown on shared card images). No third-party translations are included.
