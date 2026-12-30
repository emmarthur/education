#!/usr/bin/env bash
set -euo pipefail

ALL_MAPS=(
    DefaultLarge DefaultMedium DefaultSmall EscapeTheNight Meow Nofreecheese
    TheHeist ZeroDay arrows averyfineline averystrangespace canyoudig
    cheesebottles cheesefarm cheeseguardians closeup corridorofdoomanddespair
    dirtfulcat dirtpassageway evileye hatefullattice jail keepout knifefight
    mercifullattice minimaze peaceinourtime pipes popthecork rift
    safelycontained sittingducks starvation streetsofnewyork thunderdome tiny
    toomuchcheese trapped uneruesansfin wallsofparadis whatsthecatdoin whereisthecheese
)

usage() {
    echo "Usage: $0 <teamA> <teamB> <map|all> <0|1>" >&2
    echo "  teamA  Bot folder name under src, for example ratatouillians" >&2
    echo "  teamB  Bot folder name under src, for example finalsbot" >&2
    echo "  map    Map name, for example tiny or DefaultSmall" >&2
    echo "  all    Run all 42 maps one after the other" >&2
    echo "  0      Headless (no GUI)" >&2
    echo "  1      Open the Battlecode client and wait for it" >&2
    exit 1
}

if [[ $# -lt 4 ]]; then
    usage
fi

team_a="$1"
team_b="$2"
map="$3"
gui="$4"

if [[ "$gui" != "0" && "$gui" != "1" ]]; then
    echo "Fourth argument must be 0 or 1." >&2
    usage
fi

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd "$script_dir/../.." && pwd)"
src_dir="$repo_root/src"
team_a_dir="$src_dir/$team_a"
team_b_dir="$src_dir/$team_b"
gradle="$repo_root/gradlew"

if [[ ! -x "$gradle" && ! -f "$gradle" ]]; then
    echo "gradlew not found in $repo_root" >&2
    exit 1
fi
chmod +x "$gradle" 2>/dev/null || true

if [[ ! -d "$team_a_dir" ]]; then
    echo "Team A bot folder not found: $team_a_dir" >&2
    exit 1
fi
if [[ ! -d "$team_b_dir" ]]; then
    echo "Team B bot folder not found: $team_b_dir" >&2
    exit 1
fi

if [[ "$map" == "all" ]]; then
    maps_to_run=("${ALL_MAPS[@]}")
else
    maps_to_run=("$map")
fi

find_client() {
    local candidate
    for candidate in \
        "$repo_root/client/battlecode-client" \
        "$repo_root/client/battlecode26-client" \
        "$repo_root/client/battlecode-client-linux"
    do
        if [[ -x "$candidate" ]]; then
            echo "$candidate"
            return 0
        fi
    done
    candidate="$(find "$repo_root/client" -maxdepth 3 -type f -executable \( -name '*client*' -o -name 'battlecode*' \) 2>/dev/null | head -n 1 || true)"
    if [[ -n "${candidate}" ]]; then
        echo "$candidate"
        return 0
    fi
    return 1
}

start_client() {
    local client
    if ! client="$(find_client)"; then
        echo "Client not found. Downloading with unpackClient..."
        (cd "$repo_root" && ./gradlew unpackClient)
        if ! client="$(find_client)"; then
            echo "Battlecode client not found under $repo_root/client" >&2
            exit 1
        fi
    fi

    if pgrep -f '[b]attlecode-client|[b]attlecode26-client' >/dev/null 2>&1; then
        echo "Battlecode client is already running."
        return 0
    fi

    echo "Opening GUI: $client"
    (cd "$(dirname "$client")" && nohup "$client" >/dev/null 2>&1 &)
    sleep 2
}

run_match() {
    local map_name="$1"
    local replay="$repo_root/matches/${team_a}-vs-${team_b}-on-${map_name}.bc26"
    local gradle_args=(
        runLocal
        "-PteamA=${team_a}"
        "-PpackageNameA=${team_a}"
        "-PteamB=${team_b}"
        "-PpackageNameB=${team_b}"
        "-Pmaps=${map_name}"
        "-Preplay=${replay}"
        -PoutputVerbose=true
        --offline
    )

    if [[ "$gui" == "1" ]]; then
        gradle_args+=(-PwaitForClient=true)
        echo "Running ${team_a} vs ${team_b} on ${map_name} with GUI"
    else
        echo "Running ${team_a} vs ${team_b} on ${map_name} headless"
    fi

    ./gradlew "${gradle_args[@]}"
}

cd "$repo_root"

if [[ "$gui" == "1" ]]; then
    start_client
fi

total="${#maps_to_run[@]}"
index=0
for current_map in "${maps_to_run[@]}"; do
    index=$((index + 1))
    echo "[${index}/${total}] ${current_map}"
    run_match "$current_map"
done
