"""Считает, какими колодами играют в высших лигах: из набора IL_Replay_1115 (Hugging Face, A1A2CV3, Apache-2.0) берётся только число боёв на колоду.
Запуск: python3 make.py ПАПКА_replays cards.txt decks.txt  (cards.txt — duel/cards.txt и live/cards_extra.txt подряд)"""
import sys, glob, json, re, collections, pyarrow.parquet as pq
base = lambda k: re.sub(r'-(ev\d|hero)$', '', k).replace('-', '_')
ALIAS = {'hog_rider': 'hog', 'the_log': 'log', 'barbarian_barrel': 'barb_barrel', 'giant_snowball': 'snowball', 'elixir_collector': 'collector', 'x_bow': 'xbow'}
known = {m[1] for m in re.finditer(r'^C ([a-z_0-9]+)\|', open(sys.argv[2], encoding='utf8').read(), re.M)}
n = collections.Counter()
for f in sorted(glob.glob(sys.argv[1] + '/*.parquet')):
    for b in pq.ParquetFile(f).iter_batches(500, columns=['payload_json']):
        for js in b['payload_json'].to_pylist():
            for s in ('team', 'opponent'):
                d = frozenset(ALIAS.get(c, c) for c in (base(x['card_key']) for x in json.loads(js)['battle'][s]['players'][0]['deck']))
                if len(d) == 8: n[d] += 1
top = [(d, k) for d, k in n.most_common() if k >= 10]; keys = sorted({c for d, _ in top for c in d if c in known})
ix = {c: i for i, c in enumerate(keys)}; extra = sorted({c for d, _ in top for c in d if c not in known})
with open(sys.argv[3], 'w') as o:
    o.write(' '.join(keys) + '\n'); o.writelines('%d %s\n' % (k, ' '.join(str(ix[c]) for c in sorted(d) if c in ix)) for d, k in top)
print(len(top), 'колод,', round(100 * sum(k for _, k in top) / sum(n.values()), 1), '% боёв; карт нет у бота:', extra)
