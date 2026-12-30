import random
import subprocess
from pathlib import Path

MAX_LENGTH = 13497
POWER_OF_TWO = 13
AVERAGE = 32
OUTPUT = "measurements.csv"

# Build all the modules
subprocess.run(["make", "all"], check=True)

current_directory = Path('.')
programs = list(current_directory.glob("*.out"))

print(f"Running Programs: {' '.join(str(p) for p in programs)}")

def run_algorithm(name: str, opts: list[str]) -> str:
    completed = subprocess.run([f"./{name}", *opts], check=True, capture_output=True, text=True)
    return completed.stdout

results = [run_algorithm(programs[0], ["-c"])]

for p in programs:
    print(f"Collecting Measurements for {p}")
    # initial run to warm up the GPU
    run_algorithm(p, ["-l", str(13497)])
    for n in range(100, 13497, 100):
        results.append(run_algorithm(p, ["-l", str(n), "-n", str(AVERAGE), "-r", str(random.randint(0, 100))]))

out = Path(OUTPUT)

out.write_text("".join(results))

