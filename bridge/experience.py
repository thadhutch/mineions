"""Bounded replay of server-confirmed planner outcomes for the companions."""
import json
from pathlib import Path
import re
from threading import Lock

_lock = Lock()
_HISTORY = 128
_BOTS = ('Alder', 'Willow')


def _step(step):
    """A compact comparison key. Crafting sticks and torches are distinct tasks."""
    if not isinstance(step, dict) or not isinstance(step.get('action'), str):
        return None
    parts = [str(step[k]) for k in ('action', 'recipe', 'item', 'count', 'wood', 'roof', 'site', 'material', 'direction', 'vertical', 'length', 'height', 'enabled', 'radius', 'type', 'entity') if k in step]
    if 'position' in step:
        xyz=step['position']
        if not isinstance(xyz,list) or len(xyz)!=3 or not all(type(n) is int for n in xyz):
            return None
        parts.extend(map(str,xyz))
    if all(re.fullmatch(r'[a-zA-Z0-9_./:-]{1,128}', p) for p in parts):
        return ' '.join(parts)


def _location(value):
    if isinstance(value, str):
        parts = value.rsplit(' ', 3)
        if len(parts) == 4 and all(re.fullmatch(r'-?[0-9]{1,9}', p) for p in parts[1:]):
            return parts[0], tuple(map(int, parts[1:]))


def _near(a, b):
    # Avoid conflating galleries directly above and below one another.
    return a and b and a[0] == b[0] and all(abs(x-y) <= d for x, y, d in zip(a[1], b[1], (16, 6, 16)))


def _events(events):
    if not isinstance(events, list):
        return
    for e in events[-_HISTORY:]:
        if (isinstance(e, dict) and type(e.get('id')) is int and e['id'] > 0
                and isinstance(e.get('success'), bool) and _step(e.get('step'))
                and isinstance(e.get('world'), str) and e['world']
                and isinstance(e.get('reason'), str) and _location(e.get('position'))):
            # Work.status appends continuously changing counters to stalled routes.
            reason = e['reason'].split(' logs=', 1)[0]
            yield dict(id=e['id'], world=e['world'], step=e['step'], success=e['success'],
                       reason=' '.join(reason.split())[:100], position=e['position'])


def _update(path, name, outcomes):
    # One worker per companion. Keep both histories in the same atomic snapshot.
    with _lock:
        try:
            saved = json.loads(path.read_text())
        except (FileNotFoundError, ValueError):
            saved = {}
        if not isinstance(saved, dict):
            saved = {}
        history = {bot: list(_events(saved.get(bot))) for bot in _BOTS}
        # Sequence numbers can restart when a server gets a new world.
        indexed = {(e['world'], e['id']): e for e in history[name]}
        for event in _events(outcomes):
            indexed.setdefault((event['world'], event['id']), event)
        merged = list(indexed.values())[-_HISTORY:]
        if merged != history[name]:
            history[name] = merged
            tmp = path.with_suffix('.tmp')
            tmp.write_text(json.dumps(history))
            tmp.replace(path)
        return history


def _examples(bot, events, target, here, world):
    """Only attribute a retry when all intervening steps completed in order."""
    failed = None
    between = []
    count = 0
    local = sorted((e for e in events if e['world'] == world), key=lambda e: e['id'])
    for index, event in enumerate(local):
        location = _location(event['position'])
        if failed and event['id'] != local[index-1]['id'] + 1:
            failed = None
        if location[0] != here[0]:
            failed = None
            continue
        step = _step(event['step'])
        if step != target:
            if failed and event['success'] and len(between) < 8:
                between.append(step)
            else:
                failed = None
            continue
        if failed and between:
            if event['success']:
                yield dict(failed, between=between, retry='succeeded')
            else:
                yield dict(failed, between=between, retry='failed', retryBlockedBy=event['reason'])
        if event['success']:
            failed = None
            continue
        count = (count+1 if failed and failed['blockedBy'] == event['reason']
                 and _near(location, _location(failed['at'])) else 1)
        failed = dict(bot=bot, step=target, at=event['position'], blockedBy=event['reason'])
        between = []
    if failed and count >= 2 and _near(here, _location(failed['at'])):
        yield dict(failed, failures=count)


def observe(obs, folder):
    """Record new outcomes and return up to three examples for the active step."""
    planner = obs.get('planner')
    name = obs.get('name')
    world, here = obs.get('world'), _location(obs.get('position'))
    if name not in _BOTS or not isinstance(planner, dict) or not world or not here:
        return []
    try:
        history = _update(Path(folder)/'experience.json', name, planner.get('outcomes'))
    except OSError as exc:
        # Disk trouble must never block an in-game decision.
        print('Experience unavailable', type(exc).__name__, flush=True)
        return []
    steps = planner.get('steps')
    if isinstance(steps, list) and steps:
        target = _step(steps[0])
    elif obs.get('job') == 'mine':
        target = 'mine'
    else:
        return []
    blocker = str(planner.get('blocked', ''))
    # Prefer recent evidence per approach. Don't flood the prompt with the same retry.
    ranked = {}
    for bot, events in history.items():
        for example in _examples(bot, events, target, here, world):
            # Visit IDs resolve only in the originating companion's own map.
            if bot != name and any(step.startswith('visit ') for step in [target, *example.get('between', [])]):
                continue
            near = _near(here, _location(example['at']))
            matching = bool(example['blockedBy'] and example['blockedBy'] in blocker)
            if not near and not matching:
                continue
            key = (bot, tuple(example.get('between', [])))
            priority = (matching, near, bot == name)
            if key not in ranked or priority >= ranked[key][0]:
                ranked.pop(key, None)
                ranked[key] = (priority, example)

    result = []
    # Rank only after deduplication, so a later failed retry can supersede
    # a success. Keep local repeat warnings, then prefer verified recoveries
    # from either companion over equally relevant unsuccessful experiments.
    def relevance(pair):
        (matching, near, own), example = pair
        return matching, near, 'failures' in example, example.get('retry') == 'succeeded', own

    for _, example in sorted(reversed(list(ranked.values())), key=relevance, reverse=True):
        if len(json.dumps(result + [example])) <= 1200:
            result.append(example)
        if len(result) == 3:
            break
    return result
