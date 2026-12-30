"""Build unchanged reference kernels and collect matched compute-only timings."""

import argparse
import csv
import hashlib
import json
import shlex
import shutil
import subprocess
import tempfile
from datetime import datetime, timezone
from pathlib import Path


def capture(command, cwd):
    result = subprocess.run(command, cwd=cwd, text=True, capture_output=True)
    return result.stdout.strip() if result.returncode == 0 else result.stderr.strip()


def main():
    visualizations = Path(__file__).resolve().parent
    directory = visualizations.parent / "kernels"
    root = visualizations.parent.parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runs", type=int, default=200)
    parser.add_argument("--output-dir", type=Path, default=visualizations.parent / "results/data/comparison")
    parser.add_argument("--nvcc", default="nvcc")
    parser.add_argument("--cxx", default="g++")
    parser.add_argument("--nvcc-flags", default="-O2 -arch=sm_86 -lineinfo -rdc=true")
    args = parser.parse_args()
    if not 1 <= args.runs <= 2147483647:
        parser.error("--runs must be between 1 and 2147483647")
    flags = shlex.split(args.nvcc_flags)
    started = datetime.now(timezone.utc).isoformat()
    references = [
        ("emmanuel/control_divergence/reduction_simple_cuda.cu", "emmanuel_divergent_main"),
        ("emmanuel/control_divergence/reduction_sa.cu", "emmanuel_sequential_main"),
        ("emmanuel/global_memory_access/reduction_shared.cu", "emmanuel_shared_main"),
        ("henry/parallel.cu", "henry_parallel_main"),
    ]
    kernels = [
        "reduction_utils.cu", "warp_level_primitives.cu", "two_stage_warp_primitive.cu",
        "arbitary_sized_reduction.cu", "thread_coarsened.cu",
    ]
    sources = [directory / name for name in kernels + ["compare_kernels.cu", "reduction_utils.cuh"]]
    sources += [root / name for name, _ in references]
    sources += [root / "henry/sequential.cpp", root / "henry/lib.cpp", root / "henry/lib.h"]
    sources += [Path(__file__).resolve(), visualizations / "comparison_plots.py",
                visualizations / "plot_common.py", directory / "Makefile"]
    source_hashes = {str(path.relative_to(root)): hashlib.sha256(path.read_bytes()).hexdigest()
                     for path in sources}
    with tempfile.TemporaryDirectory(prefix="cs435-comparison-") as temporary:
        build = Path(temporary)
        objects = []
        for name, main_name in references:
            output = build / f"{main_name}.o"
            subprocess.run(
                [args.nvcc, *flags, f"-Dmain={main_name}", "-diag-suppress=940",
                 "-Xcompiler=-Wno-return-type", "-c", str(root / name), "-o", str(output)],
                check=True,
            )
            objects.append(output)
        for name in ("sequential", "lib"):
            output = build / f"{name}.o"
            command = [args.cxx, "-O2", "-Wno-return-type"]
            if name == "sequential":
                command += ["-Dmain=henry_sequential_main"]
            subprocess.run(command + ["-c", str(root / f"henry/{name}.cpp"), "-o", str(output)], check=True)
            objects.append(output)
        # Compile the exact same coarsened source at each constant factor.
        for factor in (1, 2, 8, 16):
            output = build / f"coarsened_{factor}.o"
            subprocess.run(
                [args.nvcc, *flags, f"-DCOARSENED_COARSE_FACTOR={factor}",
                 f"-Dlaunch_thread_coarsened=launch_coarsened_{factor}",
                 f"-DthreadCoarsenedSumReductionKernel=threadCoarsenedKernel{factor}",
                 "-c", str(directory / "thread_coarsened.cu"), "-o", str(output)],
                check=True,
            )
            objects.append(output)
        executable = build / "compare.out"
        subprocess.run(
            [args.nvcc, *flags, "-o", str(executable), str(directory / "compare_kernels.cu"),
             *[str(directory / name) for name in kernels], *map(str, objects)], check=True,
        )
        subprocess.run([str(executable), "-r", str(args.runs), "-o", str(build)], check=True)
        for name, count in (("kernel_timings.csv", 38), ("coarsening.csv", 15)):
            with (build / name).open() as file:
                rows = list(csv.DictReader(file))
            if len(rows) != count or any(int(row["NUMBER_OF_RUNS"]) != args.runs for row in rows):
                raise ValueError(f"Incomplete results: {name}")
        metadata = {
            "started_utc": started,
            "finished_utc": datetime.now(timezone.utc).isoformat(),
            "timed_runs_per_configuration": args.runs,
            "warmup_runs_per_configuration": 5,
            "input": "Identical float arrays of ones; each sum checked outside timing.",
            "timing": "CUDA events around complete GPU reduction; CPU CLOCK_MONOTONIC.",
            "excluded": "All allocations, H2D/D2H copies, input/output resets, Henry scratch setup.",
            "precision": "CPU accumulates in double; Henry GPU uses float block sums then double; others float.",
            "order": "Configuration order rotated each repetition.",
            "single_block_launches": "N/2 threads, N input elements, no zero padding; N=1024 or 2048.",
            "coarsening": "1024 threads/block; factors 1,2,4,8,16 mean 2,4,8,16,32 inputs/thread.",
            "gpu": capture(["nvidia-smi", "--query-gpu=name,driver_version,memory.total,compute_cap",
                            "--format=csv,noheader"], root),
            "cpu": capture(["lscpu"], root),
            "host": capture(["hostname"], root),
            "compiler": capture([args.nvcc, "--version"], root),
            "cuda_flags": flags,
            "cpu_flags": ["-O2"],
            "git_head": capture(["git", "rev-parse", "HEAD"], root),
            "source_sha256": source_hashes,
            "data_sha256": {name: hashlib.sha256((build / name).read_bytes()).hexdigest()
                            for name in ("kernel_timings.csv", "coarsening.csv")},
        }
        if any(hashlib.sha256(path.read_bytes()).hexdigest() != source_hashes[str(path.relative_to(root))]
               for path in sources):
            raise ValueError("Source changed during collection; results not published")
        args.output_dir.mkdir(parents=True, exist_ok=True)
        for name in ("kernel_timings.csv", "coarsening.csv"):
            shutil.copyfile(build / name, args.output_dir / name)
        (args.output_dir / "metadata.json").write_text(json.dumps(metadata, indent=2) + "\n")
    print(f"Saved measured data and provenance to {args.output_dir}")


if __name__ == "__main__":
    main()
