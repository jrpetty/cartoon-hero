#!/usr/bin/env bash
# The whole suite, split into independent groups that run side by side (one
# Godot process each, about equal in length), with the timing-sensitive files
# last, on their own, so other groups can't skew their numbers.
#   bash tests/run_all.sh [log-dir]
cd "$(dirname "$0")/.." || exit 1
logs="${1:-$(mktemp -d)}"; mkdir -p "$logs"
timed="test_ai_perf test_world_perf"
g1="test_ai_parity"
g2="test_ai_economy test_ai_terrain_sense"
g3="test_ai_oaths test_ai_personalities test_warband test_warband_parity test_warband_screen test_warband_terrain test_warband_balance test_autobattle test_items_traits"
rest=""
for f in tests/test_*.gd; do
  n=$(basename "$f" .gd)
  [ "$n" = test_case ] && continue
  case " $timed $g1 $g2 $g3 " in *" $n "*) ;; *) rest="$rest $n";; esac
done
i=0; pids=()
for g in "$g1" "$g2" "$g3" "$rest"; do
  i=$((i+1)); nice -n 5 tests/run.sh $g > "$logs/group$i.log" 2>&1 & pids+=($!)
done
bad=0
for p in "${pids[@]}"; do wait "$p" || bad=1; done
tests/run.sh $timed > "$logs/group5.log" 2>&1 || bad=1
grep -h "passed," "$logs"/group*.log
grep -h -A4 "✗\|SCRIPT ERROR" "$logs"/group*.log | head -60
[ $bad = 0 ] && echo "ALL PASSED" || echo "FAILURES (logs in $logs)"
exit $bad
