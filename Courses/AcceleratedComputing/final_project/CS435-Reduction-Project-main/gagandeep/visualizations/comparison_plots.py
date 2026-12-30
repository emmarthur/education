"""Generate the three comparison figures and two timing tables."""

import argparse
import hashlib
import json
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from matplotlib.ticker import FuncFormatter

import plot_common as common
from plot_common import FACTORS, ORDER


def all_kernel_chart(group, runs, output):
    labels = (
        "Sequential\nCPU", "Interleaved", "Sequential\naddressing", "Shared-Memory\nTree",
        "Two-Pass\nReduction", "Warp-Level\nPrimitive", "Two Stage\nWarp-Level\nPrimitive",
        "Arbitrary Input\nSize Kernel", "Thread\nCoarsened Kernel\n($4\\times$)",
    )
    means = np.array([group[name]["MS_AVG"] for name in ORDER])
    deviations = np.array([group[name]["MS_STDDEV"] for name in ORDER])
    colors = (
        "#8c8c8c", "#c44e52", "#4c72b0", "#dd8452", "#937860",
        "#55a868", "#64b5cd", "#8172b3", "#da8bc3",
    )
    with common.style():
        figure, axis = plt.subplots(figsize=(10, 6.2))
        positions = np.arange(len(ORDER))
        axis.bar(positions, means, width=0.66, color=colors, yerr=deviations,
                 capsize=3, error_kw={"ecolor": "#374151", "elinewidth": 0.9}, zorder=2)
        for position, mean, deviation in zip(positions, means, deviations):
            axis.text(position, mean + deviation + max(means) * 0.02, f"{mean:.5f}",
                      ha="center", va="bottom", fontsize=9, color=common.TEXT)
        axis.set_xticks(positions, labels)
        axis.set_ylabel("Mean compute time (ms)")
        axis.set_ylim(0, max(means + deviations) * 1.16)
        axis.yaxis.grid(True, color=common.GRID, linewidth=0.8)
        common.clean(axis)
        common.heading(figure, "Reduction Performance at 2,048 Elements",
                       f"{runs} timed runs per implementation; "
                       "error bars show $\\pm1$ standard deviation")
        figure.tight_layout(rect=(0, 0, 1, 0.90))
        common.save(figure, output / "all_kernels_2048")


def multiblock_chart(groups, runs, output):
    series = (
        ("sequential", "Sequential CPU", "#8c8c8c", "o"),
        ("parallel_cuda", "Two-Pass Reduction", "#937860", "s"),
        ("arbitrary_warp", "Arbitrary Input Size Kernel", "#55a868", "^"),
        ("thread_coarsened", "Thread Coarsened Kernel ($4\\times$)", "#8172b3", "D"),
    )
    sizes = sorted(groups)
    with common.style():
        figure, axis = plt.subplots(figsize=(9, 5.4))
        for name, label, color, marker in series:
            axis.plot(sizes, [groups[size][name]["MS_AVG"] for size in sizes],
                      color=color, marker=marker, markersize=5.5, linewidth=1.8,
                      label=label, zorder=3)
        axis.set_xscale("log", base=2)
        axis.set_yscale("log")
        axis.set_xticks(sizes, [f"{size:,}" for size in sizes])
        axis.set_xlabel("Input elements")
        axis.set_ylabel("Mean compute time (ms, log scale)")
        axis.set_xlim(sizes[0] * 0.88, sizes[-1] * 1.12)
        values = [groups[size][name]["MS_AVG"]
                  for size in sizes for name, *_ in series]
        axis.set_ylim(min(values) * 0.7, max(values) * 1.35)
        axis.xaxis.grid(True, color=common.GRID, linewidth=0.8)
        axis.yaxis.grid(True, which="major", color=common.GRID, linewidth=0.8)
        axis.yaxis.set_major_formatter(FuncFormatter(lambda value, _: f"{value:g}"))
        axis.minorticks_off()
        common.clean(axis)
        axis.legend(loc="upper center", bbox_to_anchor=(0.5, 1.14), ncol=4,
                    frameon=False, fontsize=9, handlelength=1.8, columnspacing=1.2)
        common.heading(figure, "Multi-Block Reduction Scaling",
                       f"Mean compute time across input sizes; "
                       f"{runs} timed runs after five warm-ups")
        figure.tight_layout(rect=(0, 0, 1, 0.88))
        common.save(figure, output / "multiblock_scaling")


def coarsening_chart(groups, runs, output):
    colors = ("#4c72b0", "#dd8452", "#55a868")
    markers = ("o", "s", "^")
    ratios = {}
    for n, group in groups.items():
        baseline = group[1]["MS_AVG"]
        ratios[n] = [group[f]["MS_AVG"] / baseline for f in FACTORS]
    values = [value for series in ratios.values() for value in series]
    with common.style():
        figure, axis = plt.subplots(figsize=(9, 5.4))
        for index, (n, series) in enumerate(sorted(ratios.items())):
            axis.plot(FACTORS, series, color=colors[index], marker=markers[index],
                      markersize=6, linewidth=1.8, label=f"{n:,} elements")
        axis.axhline(1.0, color=common.MUTED, linewidth=1.0,
                     linestyle=(0, (5, 4)), zorder=0)
        axis.text(1.02, 1.012, "no change from factor 1", color=common.MUTED,
                  fontsize=8.5, ha="left", va="bottom")
        axis.set_xscale("log", base=2)
        axis.set_xticks(FACTORS, [str(f) for f in FACTORS])
        axis.set_xlabel("Coarsening factor c (2c elements per thread)")
        axis.set_ylabel("Time relative to factor 1")
        axis.set_ylim(min(0.9, min(values) - 0.05), max(1.1, max(values) + 0.05))
        axis.yaxis.grid(True, color=common.GRID, linewidth=0.8)
        common.clean(axis)
        axis.legend(title="Input size", frameon=False, loc="lower left")
        common.heading(figure, "Thread Coarsening at 1,024 Threads per Block",
                       f"{runs} timed runs after five warm-ups; "
                       "factor c means 2c inputs per thread")
        figure.tight_layout(rect=(0, 0, 1, 0.90))
        common.save(figure, output / "coarsening_factors")


def main():
    results = Path(__file__).resolve().parent.parent / "results"
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", type=Path, default=results / "data/comparison")
    parser.add_argument("--output-dir", type=Path, default=results / "comparison")
    args = parser.parse_args()
    try:
        metadata = json.loads((args.data_dir / "metadata.json").read_text())
        runs = metadata["timed_runs_per_configuration"]
        for name, expected in metadata["data_sha256"].items():
            if hashlib.sha256((args.data_dir / name).read_bytes()).hexdigest() != expected:
                raise ValueError(f"{name}: does not match the recorded measurement hash")
        timings = common.load_timings(args.data_dir / "kernel_timings.csv", runs)
        coarsening = common.load_coarsening(args.data_dir / "coarsening.csv", runs)
        args.output_dir.mkdir(parents=True, exist_ok=True)
        all_kernel_chart(timings[2048], runs, args.output_dir)
        multiblock_chart(timings, runs, args.output_dir)
        coarsening_chart(coarsening, runs, args.output_dir)
        common.write_tables(timings, coarsening, runs, args.output_dir)
    except (OSError, ValueError, KeyError, TypeError) as error:
        parser.exit(1, f"Error: {error}\n")
    print(f"Saved three PNG/PDF figures and two timing tables to {args.output_dir}")


if __name__ == "__main__":
    main()
