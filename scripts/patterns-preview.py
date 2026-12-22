import argparse
from datetime import date, datetime, timedelta, timezone
import json
from pathlib import Path
from random import Random


def stamp(day, hour=19):
    return dict(at=f"{day}T{hour:02}:15:00Z", zone="UTC")


def wearable(day, steps, minutes):
    wake = datetime(day.year, day.month, day.day, 7, 30, tzinfo=timezone.utc)
    start = wake - timedelta(minutes=minutes)
    phases = []
    elapsed = 0
    for kind, length in [("light", 52), ("deep", 68), ("light", 94), ("rem", 31),
                         ("awake", 9), ("light", minutes - 302), ("rem", 48)]:
        phases.append(dict(kind=kind, startSecond=elapsed, endSecond=elapsed + length * 60))
        elapsed += length * 60
    detail = dict(start=start.isoformat(), end=wake.isoformat(), phases=phases)
    return dict(date=str(day), steps=steps, sleepMinutes=minutes, stepsSource="Demo watch",
                sleepSource="Demo watch", sleepDetail=detail, sleepPeriods=None, stepHours=None)


def generate(end):
    rng = Random(123)
    start = end - timedelta(days=119)
    course = dict(id="sample", name="Example tablets", start=str(start), end=None,
                  ended=False, **stamp(start, 7))
    regimens, doses, days, checks, activities, readings = [], [], [], [], [], []
    previous_steps = 0
    shopping_dates = set()
    for age in range(119, -1, -1):
        day = end - timedelta(days=age)
        key = str(day)
        if age in (119, 4):
            regimen = dict(courseId=course["id"], strength="5 mg", amount="1" if age == 119 else "2",
                           unit="tablet", schedule="Morning")
            regimens.append(dict(id=key, effective=key, **regimen, **stamp(day, 7)))
        doses.append(dict(id=key, date=key, regimenId=regimens[-1]["id"], slot="am",
                          status="Skipped" if age % 31 == 6 else "Taken", asNeeded=False,
                          time="08:15", reason=None, **regimen, **stamp(day, 8)))
        work = day.weekday() in (0, 2, 4) or (day.weekday() == 1 and age % 3 == 0)
        shopping = day.weekday() == 5 or age % 11 == 3
        cooking = age % 3 != 1
        social = age % 4 == 1
        if shopping:
            shopping_dates.add(day)
        steps = rng.randint(900, 3900) + (2700 if shopping or age % 5 == 1 else 0)
        tired = day - timedelta(days=2) in shopping_dates or previous_steps > 4200
        am = rng.choice([1, 0, 1, 1, 2] if tired else [1, 2, 2, 3, 3, 4])
        pm = max(0, min(4, am + rng.choice([-2, -1, -1, -1, 0] if work else [-1, 0, 0, 1])))
        previous_steps = steps
        minutes = rng.randint(365, 545)
        readings.append(wearable(day, steps, minutes))
        days.append(dict(date=key, work=work, social=social, household=cooking or shopping,
                         wellbeing=pm, impact=None, context=[], noRests=None, stress=None,
                         caffeineTimes=None, alcoholTimes=None, comment=None, **stamp(day)))
        fog = rng.choice([0, 1, 1, 2])
        for slot, energy, severity in [("am", am, fog), ("pm", pm, min(3, fog + (age % 4 != 0)))]:
            if (age % 23 == 5 and slot == "am") or (age % 29 == 12 and slot == "pm"):
                continue
            symptoms = {"Brain fog": -1 if age % 13 == 2 and slot == "pm" else severity}
            if age % 3 == 0:
                symptoms["Headache"] = -1 if slot == "am" else 2
            checks.append(dict(date=key, slot=slot, energy=energy, symptoms=symptoms,
                               sleep=(minutes - 360) // 50 if slot == "am" else None,
                               **stamp(day, 8 if slot == "am" else 19)))
        for active, group, tag in [(work, "Work", "Meetings"), (shopping, "Household", "Shopping"),
                                   (cooking, "Household", "Cooking"), (social, "Socialising", "Call"),
                                   (age % 3 == 2, None, "Rest")]:
            if active:
                activities.append(dict(id=f"{key}-{tag}", date=key, tags=[group, tag] if group else [tag],
                                       duration="30–59 min" if not group else None, effort=None,
                                       demands=[], worth=None, workLength=None, workPlace=None,
                                       workSetup=False, restKind=None if group else tag,
                                       restPeriod=None if group else "Afternoon", restEnergy=None,
                                       **stamp(day)))
    return dict(format="ChilliBook", version=13, days=days, checks=checks, activities=activities,
                courses=[course], regimens=regimens, doses=doses, wearable=readings,
                prefs=dict(id=1, theme="system", morningReminder=None, eveningReminder=None,
                           workPin=None, activityPins={}, hiddenActivityTags=[]))


def add_combinations(diary):
    rng = Random(119)
    rest_dates = set()
    shopping = []
    for entry in diary["activities"]:
        if entry["restKind"]:
            rest_dates.add(entry["date"])
            kind = rng.choice(["Rest", "Nap"])
            entry.update(tags=[kind], restKind=kind,
                         restEnergy=rng.choice(["Lower", "About the same", "Higher"]),
                         duration=rng.choice(["15–29 min", "30–59 min", "1 hr or more"]))
            continue
        group, tag = entry["tags"]
        if tag == "Shopping":
            shopping.append(date.fromisoformat(entry["date"]))
        entry.update(effort=rng.choice(["Light", "Moderate", "High"]),
                     demands=rng.choice([["Physical", "Upright"], ["Sensory"], ["Thinking"]]))
        if group == "Work":
            entry["workLength"] = rng.choice(["Part day", "Full day"])
        else:
            entry.update(duration=rng.choice(["Under 15 min", "15–60 min", "Over an hour"]),
                         worth=rng.choice(["Yes", "Mixed", "No"]))

    for day in diary["days"]:
        if day["date"] not in rest_dates and rng.random() < .8:
            day["noRests"] = True
        day.update(stress=rng.choice([None, 0, 1, 2, 3, 4]),
                   caffeineTimes=rng.choice([None, [], ["Morning"], ["Morning", "Afternoon"], ["Evening"]]),
                   alcoholTimes=rng.choice([None, [], [], [], ["Afternoon"], ["Evening"]]))

    checks = {}
    for check in diary["checks"]:
        checks[date.fromisoformat(check["date"]), check["slot"]] = check
        if rng.random() < .8:
            check["symptoms"]["Heavy fatigue"] = rng.randrange(4)
        if rng.random() < .6:
            check["symptoms"]["Dizzy when upright"] = rng.randrange(4)

    # Similar first mornings in both groups. Give the second morning priority
    # when consecutive shopping dates share a follow-up.
    for i, day in enumerate(shopping):
        if evening := checks.get((day, "pm")):
            evening["symptoms"]["Brain fog"] = rng.choice([2, 3]) if i % 2 else 1
        if first := checks.get((day + timedelta(days=1), "am")):
            first["energy"] = rng.choice([0, 1]) if i % 4 in (1, 2) else rng.choice([2, 3])
    for i, day in enumerate(shopping):
        if second := checks.get((day + timedelta(days=2), "am")):
            low = (i % 2 == 1) != (i % 12 in (4, 9))
            second["energy"] = rng.choice([0, 1]) if low else rng.choice([2, 3, 4])


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("output", type=Path)
    parser.add_argument("--end", type=date.fromisoformat, required=True)
    parser.add_argument("--combined", action="store_true", help="Include overlapping factors and delayed outcomes")
    args = parser.parse_args()
    diary = generate(args.end)
    if args.combined:
        add_combinations(diary)
    with args.output.open("x", encoding="utf-8") as stream:
        json.dump(diary, stream, indent=2)
