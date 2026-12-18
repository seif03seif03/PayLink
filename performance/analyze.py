"""Summarize k6 JSON points for the measured 60-second interval."""
import csv
import datetime as dt
import json
import math
import sys
from collections import Counter
from pathlib import Path

source = Path(sys.argv[1])
points = []
start = None
with source.open(encoding="utf-8") as stream:
    for line in stream:
        row = json.loads(line)
        if row.get("type") != "Point":
            continue
        metric = row.get("metric")
        data = row["data"]
        if metric == "measurement_marker":
            start = dt.datetime.fromisoformat(data["time"].replace("Z", "+00:00"))
        if metric in {"payment_held", "payment_errors", "dropped_iterations", "paylink_server_ms", "http_req_duration"} and data.get("tags", {}).get("scenario") == "measured":
            points.append((metric, dt.datetime.fromisoformat(data["time"].replace("Z", "+00:00")), data["value"]))
if start is None:
    raise SystemExit("No measurement marker found")
duration = 60
counts = {metric: Counter() for metric in ("payment_held", "payment_errors", "dropped_iterations")}
times = {metric: [] for metric in ("paylink_server_ms", "http_req_duration")}
all_counts = Counter()
for metric, timestamp, value in points:
    all_counts[metric] += 1 if metric in times else value
    second = math.floor((timestamp - start).total_seconds())
    if 0 <= second < duration:
        if metric in counts:
            counts[metric][second] += value
        else:
            times[metric].append(value)
def percentile(values, q):
    if not values:
        return None
    values = sorted(values)
    pos = (len(values) - 1) * q
    low = math.floor(pos)
    high = math.ceil(pos)
    return values[low] + (values[high] - values[low]) * (pos - low)
output = {
    "measured_start_utc": start.isoformat(), "duration_seconds": duration,
    "accepted_in_window": int(sum(counts["payment_held"].values())),
    "accepted_by_end_of_grace": int(all_counts["payment_held"]),
    "errors_in_window": int(sum(counts["payment_errors"].values())),
    "errors_by_end_of_grace": int(all_counts["payment_errors"]),
    "dropped_in_window": int(sum(counts["dropped_iterations"].values())),
    "dropped_total": int(all_counts["dropped_iterations"]),
    "server_samples_in_window": len(times["paylink_server_ms"]),
    "server_p95_ms_in_window": percentile(times["paylink_server_ms"], .95),
    "http_p95_ms_in_window": percentile(times["http_req_duration"], .95),
    "accepted_per_second_min": int(min(counts["payment_held"][i] for i in range(duration))),
    "accepted_per_second_max": int(max(counts["payment_held"][i] for i in range(duration))),
}
target = source.parent / "window-summary.json"
target.write_text(json.dumps(output, indent=2) + "\n", encoding="utf-8")
with (source.parent / "per-second.csv").open("w", newline="", encoding="utf-8") as stream:
    writer = csv.writer(stream)
    writer.writerow(["second", "utc_start", "accepted", "errors", "dropped"])
    for sec in range(duration):
        writer.writerow([sec, (start + dt.timedelta(seconds=sec)).isoformat(),
                         int(counts["payment_held"][sec]), int(counts["payment_errors"][sec]),
                         int(counts["dropped_iterations"][sec])])
print(json.dumps(output, indent=2))
