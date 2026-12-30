"""Shared data loading, styling, and table helpers for the comparison plots."""

import csv
import logging
import math

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.font_manager import FontProperties

logging.getLogger("fontTools.ttLib.tables._h_e_a_d").setLevel(logging.ERROR)

TEXT = "#111827"
MUTED = "#6b7280"
GRID = "#e5e7eb"
AXIS = "#9ca3af"
TITLE_FONT = FontProperties(family="cmb10", size=15)

ORDER = (
    "sequential", "emmanuel_divergent", "emmanuel_sequential", "emmanuel_shared",
    "parallel_cuda", "warp_level", "two_stage_warp", "arbitrary_warp", "thread_coarsened",
)
MULTI = ("sequential", "parallel_cuda", "arbitrary_warp", "thread_coarsened")
FACTORS = (1, 2, 4, 8, 16)


def read_rows(path, runs):
    """Read one measurement CSV and validate every row used by the figures."""
    with path.open(newline="") as file:
        rows = list(csv.DictReader(file))
    if not rows:
        raise ValueError(f"{path}: no results")
    for row in rows:
        for field in ("DATA_LENGTH", "DATA_BYTES", "BLOCK_DIM", "GRID_DIM",
                      "NUMBER_OF_RUNS", "COARSE_FACTOR"):
            row[field] = int(row[field])
        for field in ("MS_AVG", "MS_STDDEV", "SUM"):
            row[field] = float(row[field])
            if not math.isfinite(row[field]):
                raise ValueError(f"{path}: nonfinite {field}")
        n, name = row["DATA_LENGTH"], row["ALGORITHM_NAME"]
        if (name not in ORDER or n < 1 or row["NUMBER_OF_RUNS"] != runs
                or row["DATA_BYTES"] != 4 * n or row["SUM"] != n
                or row["MS_AVG"] <= 0 or row["MS_STDDEV"] < 0):
            raise ValueError(f"{path}: invalid measurement")
        threads, factor = row["BLOCK_DIM"], row["COARSE_FACTOR"]
        if name == "sequential":
            if threads != 0 or row["GRID_DIM"] != 0 or row["TIMER"] != "CLOCK_MONOTONIC":
                raise ValueError(f"{path}: invalid CPU timing metadata")
        else:
            inputs = 2 * factor if name == "thread_coarsened" else 2
            if (threads < 32 or threads > 1024 or row["TIMER"] != "CUDA_EVENT"
                    or (name == "thread_coarsened" and (threads != 1024 or factor not in FACTORS))
                    or row["GRID_DIM"] != (n + inputs * threads - 1) // (inputs * threads)):
                raise ValueError(f"{path}: invalid launch metadata")
    return rows


def load_timings(path, runs):
    timings = {}
    for row in read_rows(path, runs):
        group = timings.setdefault(row["DATA_LENGTH"], {})
        if row["ALGORITHM_NAME"] in group:
            raise ValueError("Duplicate kernel timing")
        group[row["ALGORITHM_NAME"]] = row
    if len(timings) != 7 or 2048 not in timings:
        raise ValueError("Incomplete input-size sweep")
    for n, group in timings.items():
        if set(group) != set(ORDER if n <= 2048 else MULTI):
            raise ValueError(f"Incomplete kernel set at N={n}")
    return timings


def load_coarsening(path, runs):
    groups = {}
    for row in read_rows(path, runs):
        group = groups.setdefault(row["DATA_LENGTH"], {})
        if row["ALGORITHM_NAME"] != "thread_coarsened" or row["COARSE_FACTOR"] in group:
            raise ValueError("Invalid or duplicate coarsening configuration")
        group[row["COARSE_FACTOR"]] = row
    if len(groups) != 3 or any(set(group) != set(FACTORS) for group in groups.values()):
        raise ValueError("Incomplete coarsening sweep")
    return groups


def style():
    return plt.rc_context({
        "font.family": "serif", "font.serif": ["cmr10"],
        "mathtext.fontset": "cm", "axes.formatter.use_mathtext": True,
        "axes.unicode_minus": False, "font.size": 10,
        "pdf.fonttype": 42, "ps.fonttype": 42,
        "axes.labelsize": 11, "xtick.labelsize": 9.5, "ytick.labelsize": 9.5,
    })


def save(figure, path):
    for extension in ("png", "pdf"):
        figure.savefig(path.with_suffix(f".{extension}"), dpi=200, bbox_inches="tight")
    plt.close(figure)


def heading(figure, title, subtitle):
    figure.text(0.5, 0.975, title, ha="center", va="top",
                fontproperties=TITLE_FONT, color=TEXT)
    figure.text(0.5, 0.928, subtitle, ha="center", va="top",
                fontsize=10, color=MUTED)


def clean(axis):
    axis.set_axisbelow(True)
    axis.tick_params(axis="both", length=0, colors="#374151")
    axis.spines[["top", "right", "left"]].set_visible(False)
    axis.spines["bottom"].set_color(AXIS)


def write_tables(timings, coarsening, runs, output):
    lines = [
        r"\begin{table}[htbp]", r"  \centering", r"  \footnotesize",
        rf"  \caption{{Mean compute times (ms), {runs} timed runs after five warm-ups. "
        r"All sums equal $N$. Allocation and transfers are excluded; CPU accumulates in double. "
        r"N/A means the single-block configuration was not run at that size.}",
        r"  \label{tab:all-reduction-timings}", r"  \setlength{\tabcolsep}{3pt}",
        r"  \begin{tabular}{rrrrrrrrrr}", r"    \hline",
        r"    $N$ & CPU & \multicolumn{3}{c}{Emmanuel} & Henry & \multicolumn{4}{c}{Gagandeep} \\",
        r"    & Seq. & Div. & Seq.\ addr. & Shared & Parallel & Warp & 2-stage & Arb. & Coarse \\",
        r"    \hline",
    ]
    for n, group in sorted(timings.items()):
        cells = [f"{n:,}"] + [f"{group[name]['MS_AVG']:.6f}" if name in group else "N/A"
                             for name in ORDER]
        lines.append("    " + " & ".join(cells) + r" \\")
    lines += [r"    \hline", r"  \end{tabular}", r"\end{table}", ""]
    (output / "master_timings.tex").write_text("\n".join(lines))
    lines = [
        r"\begin{table}[htbp]", r"  \centering", r"  \small",
        rf"  \caption{{Coarsened shared-tree mean times (ms), {runs} timed runs after five warm-ups. "
        r"1,024 threads/block throughout; factor $c$ means $2c$ inputs/thread.}",
        r"  \label{tab:coarsening-timings}", r"  \begin{tabular}{rrrrrr}", r"    \hline",
        r"    $N$ & Factor 1 & Factor 2 & Factor 4 & Factor 8 & Factor 16 \\", r"    \hline",
    ]
    for n, group in sorted(coarsening.items()):
        cells = [f"{n:,}"] + [f"{group[f]['MS_AVG']:.6f}" for f in FACTORS]
        lines.append("    " + " & ".join(cells) + r" \\")
    lines += [r"    \hline", r"  \end{tabular}", r"\end{table}", ""]
    (output / "coarsening_timings.tex").write_text("\n".join(lines))
