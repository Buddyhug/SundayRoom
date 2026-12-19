"""Translate an opted-in local PCM WAV using an installed whisper.cpp CLI."""
import argparse
import json
import re
import subprocess
import tempfile
import time
import wave
from pathlib import Path


def timestamp(value):
    match = re.fullmatch(r'(\d{2}):([0-5]\d):([0-5]\d),(\d{3})', value)
    if not match:
        raise ValueError()
    h, m, s, ms = map(int, match.groups())
    return ((h * 60 + m) * 60 + s) * 1000 + ms


def read_cues(path, duration):
    if path.stat().st_size > 2 * 1024 * 1024:
        raise ValueError()
    blocks = re.split(r'\n\s*\n', path.read_text(encoding='utf-8-sig').strip())
    if len(blocks) > 2000:
        raise ValueError()
    lines = []
    previous = -1
    for block in blocks:
        parts = block.splitlines()
        if len(parts) < 3 or not parts[0].isdigit():
            raise ValueError()
        start, end = map(timestamp, parts[1].strip().split(' --> '))
        text = ' '.join(parts[2:]).strip()
        if start < previous or end <= start or end > duration + 1000 or not 0 < len(text) <= 2000:
            raise ValueError()
        previous = start
        lines.append(text)
    if sum(map(len, lines)) > 100000:
        raise ValueError()
    return lines


def edit_distance(reference, actual):
    # A bounded English reference check, not a semantic translation score.
    words = lambda s: re.findall(r"[\w']+", s.casefold())
    a, b = words(reference), words(actual)
    if not a or max(len(a), len(b)) > 1000:
        raise ValueError()
    costs = list(range(len(b) + 1))
    for i, left in enumerate(a, 1):
        row = [i]
        for j, right in enumerate(b, 1):
            row.append(min(costs[j] + 1, row[-1] + 1, costs[j-1] + (left != right)))
        costs = row
    return round(costs[-1] / len(a), 4)


def translate(cli, model, audio, language, consent=False, output=None, reference=None):
    if not consent or language not in ('nl', 'es'):
        raise ValueError()
    if output and (output.suffix.lower() != '.srt' or output.exists()):
        raise ValueError()
    if not cli.is_file() or not model.is_file() or not audio.is_file():
        raise ValueError()
    with wave.open(str(audio), 'rb') as source:
        if (source.getframerate(), source.getnchannels(), source.getsampwidth()) != (16000, 1, 2):
            raise ValueError()
        duration = source.getnframes() / 16
        if not 0 < duration <= 1800000:
            raise ValueError()
    with tempfile.TemporaryDirectory() as tmp:
        base = Path(tmp) / 'translation'
        command = [str(cli.resolve()), '-m', str(model.resolve()), '-f', str(audio.resolve()),
                   '-l', language, '-tr', '-ng', '-osrt', '-of', str(base), '-t', '2']
        start = time.monotonic()
        subprocess.run(command, check=True, timeout=1800, cwd=tmp, stdin=subprocess.DEVNULL,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elapsed = (time.monotonic() - start) * 1000
        srt = base.with_suffix('.srt')
        lines = read_cues(srt, duration)
        report = dict(ok=True, redacted=True, source=language, target='en', cues=len(lines),
                      audio_ms=round(duration), elapsed_ms=round(elapsed),
                      real_time_factor=round(elapsed / duration, 3))
        if reference:
            if reference.stat().st_size > 32000:
                raise ValueError()
            report['word_error_rate'] = edit_distance(reference.read_text(encoding='utf-8'), ' '.join(lines))
        if output:
            with output.open('xb') as destination:
                destination.write(srt.read_bytes())
        return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ('cli','model','audio','reference','output'):
        parser.add_argument('--' + key, type=Path, required=key in ('cli','model','audio'))
    parser.add_argument('--language', required=True, choices=['es','nl'])
    parser.add_argument('--consent', action='store_true', required=True)
    try:
        print(json.dumps(translate(**vars(parser.parse_args()))))
        return 0
    except (OSError, ValueError, EOFError, wave.Error, subprocess.SubprocessError):
        print(json.dumps(dict(ok=False, redacted=True, error='local_translation_failed')))
        return 1


if __name__ == '__main__':
    raise SystemExit(main())
