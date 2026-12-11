"""Render skill boards to PNG with headless Chrome.

Usage: python3 render_board.py <BoardName> [<BoardName> ...]
Writes <OUT>/board-<Name>-s.png, 1100 wide. OUT defaults to /tmp/argosy-shots;
set ARGOSY_SHOTS to change it.
"""
import os
import pathlib
import re
import subprocess
import sys

OUT = pathlib.Path(os.environ.get('ARGOSY_SHOTS', '/tmp/argosy-shots'))
BOARDS = pathlib.Path(__file__).resolve().parent.parent / 'boards'
CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'

OUT.mkdir(parents=True, exist_ok=True)
pages = OUT / 'boards-render'
pages.mkdir(exist_ok=True)

for name in sys.argv[1:]:
    src = (BOARDS / (name + '.dc.html')).read_text()
    body = re.search(r'<x-dc>(.*)</x-dc>', src, re.S).group(1)
    body = body.replace('<helmet>', '').replace('</helmet>', '').replace('{{accent}}', '#5FD4B8')
    size = re.search(r'"\$preview":\{"width":(\d+),"height":(\d+)\}', src)
    width, height = (size.group(1), size.group(2)) if size else ('1280', '720')
    page = pages / (name + '.html')
    page.write_text('<!doctype html><html><head><meta charset="utf-8"></head><body style="margin:0">' + body + '</body></html>')
    full = OUT / ('board-' + name + '.png')
    subprocess.run([
        CHROME, '--headless', '--hide-scrollbars', '--window-size=%s,%s' % (width, height),
        '--virtual-time-budget=4000', '--screenshot=' + str(full), 'file://' + str(page),
    ], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    small = OUT / ('board-' + name + '-s.png')
    subprocess.run(['sips', '-Z', '1100', str(full), '--out', str(small)], stdout=subprocess.DEVNULL)
    print(small)
