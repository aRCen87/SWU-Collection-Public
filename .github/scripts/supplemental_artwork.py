"""Preserve verified promo references and fill gaps in the weekly catalogue refresh."""
import json
from pathlib import Path


def restore_supplement(catalog, details, art, finishes):
    rows = json.loads(Path(__file__).with_name('supplemental-artwork.json').read_text())
    cards = {(row['s'], row['n']): row for row in catalog['cards']}
    urls = art['urls']
    indices = {url: index for index, url in enumerate(urls)}
    for entry in rows:
        card = entry['card']
        code, number = card['s'], card['n']
        key = code + ':' + number
        if (code, number) not in cards:
            raise ValueError('Supplemental reference lost during rebuild: ' + key)
        if not details['cards'].get(key, {}).get('en'):
            details['cards'][key] = entry['detail']
        options = finishes['cards'].setdefault(key, [])
        for finish in entry['finishes']:
            if finish not in options:
                options.append(finish)
        localized = art['cards'].setdefault(key, {})
        for lang in art['languages']:
            pair = localized.setdefault(lang, [0, 0])
            for side, url in enumerate(entry['faces'].get(lang, [])):
                if url and not urls[pair[side]]:
                    if url not in indices:
                        indices[url] = len(urls)
                        urls.append(url)
                    pair[side] = indices[url]
