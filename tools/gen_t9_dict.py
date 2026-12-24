#!/usr/bin/env python3
"""从 pinyin_simp.dict.yaml 生成 T9 九宫格数字编码词表。

映射：abc=2 def=3 ghi=4 jkl=5 mno=6 pqrs=7 tuv=8 wxyz=9（v/ü 归 8）。
音节的数字码之间保留空格，交给 Rime 的 speller 做音节切分。
"""
import re
import sys
from pathlib import Path

T9 = {}
for digits, letters in (('2', 'abc'), ('3', 'def'), ('4', 'ghi'), ('5', 'jkl'),
                        ('6', 'mno'), ('7', 'pqrs'), ('8', 'tuv'), ('9', 'wxyz')):
    for ch in letters:
        T9[ch] = digits
T9['v'] = '8'
T9['ü'] = '8'

SYL = re.compile(r'^[a-zü]+$')


def code_of(pinyin: str):
    out = []
    for syl in pinyin.split():
        if not SYL.match(syl):
            return None
        digits = []
        for ch in syl:
            d = T9.get(ch)
            if d is None:
                return None
            digits.append(d)
        out.append(''.join(digits))
    return ' '.join(out)


def main(src: Path, dst: Path) -> int:
    lines = src.read_text(encoding='utf-8').splitlines()
    # 头部到 '...' 为止
    body_start = 0
    for i, line in enumerate(lines):
        if line.strip() == '...':
            body_start = i + 1
            break

    seen = set()
    rows = []
    skipped = 0
    for line in lines[body_start:]:
        if not line.strip() or line.startswith('#'):
            continue
        parts = line.split('\t')
        if len(parts) < 2:
            continue
        text, pinyin = parts[0], parts[1]
        weight = parts[2] if len(parts) > 2 and parts[2].strip() else '1'
        code = code_of(pinyin)
        if not code:
            skipped += 1
            continue
        key = (text, code)
        if key in seen:
            continue
        seen.add(key)
        rows.append(f'{text}\t{code}\t{weight}')

    dst.write_text(
        '# Rime dictionary\n'
        '# encoding: utf-8\n'
        '# 由 tools/gen_t9_dict.py 从 pinyin_simp.dict.yaml 生成（九宫格数字编码）\n'
        '---\n'
        'name: t9_pinyin\n'
        'version: "0.1"\n'
        'sort: by_weight\n'
        '...\n'
        + '\n'.join(rows) + '\n',
        encoding='utf-8',
    )
    print(f'entries={len(rows)} skipped={skipped} out={dst}')
    return 0


if __name__ == '__main__':
    root = Path(__file__).resolve().parents[1]
    src = root / 'app/src/main/assets/rime/pinyin_simp.dict.yaml'
    dst = root / 'app/src/main/assets/rime/t9_pinyin.dict.yaml'
    sys.exit(main(src, dst))
