# CS435: Reduction

Emmanuel Arthur, Gagandeep Bhatia, Henry Oberholtzer

## Project Goal

Explore the reduction parallel pattern in the HKH textbook,
specified in Chapter 10.

Implement several versions of the pattern,
then conduct a comparative performance study to evaluate
the different approaches.

## Variations

### Memory Access Divergence

> Further research is needed on this section
> Needs to be implemented & evaluated

### Warp Level Primitives

> Further research is needed on this section
> Needs to be implemented & evaluated

## Performance Analysis Strategy

> Further research is needed in this section

### Baseline

Take multiple performance measurements of a CPU implementation.

`src/sequential_reduction.cpp`

Take measurments of multiple operation types (sum, max, min),
at varying sizes of input array.

Measure cycles, memory used, and overall operation time (`time`)

### Simple Reduction Tree:
`src/parallel_reduction.cu::SimpleSumReductionKernel`

## Deliverables

- Project Report: Due Dec 4th AOE (could be in this repo!)
    - 5 pages at 11pt font with figures & tables
    - max length 10 pages
    - figures should be clear, axes labelled
    - Sections:
        - Introduction (with goals)
        - Experimental Design
        - Results
        - Conclusions
        - Future Work
        - References

- Code and Data: Due Dec 4 AOE  (this repo)
    - All materials related to the hands on effort.

- Presentation: Due Dec 7 AOE (could be in this repo!)
    - Submitted before start of final exam.
    - All team members must present & answer questions.

- Personal contribution: Due Dec 7 AOE
    - Emailed description of individual project contributions

Group grade is 40% report, 30% ideas/contribution, 30% presentation.

# Repo

Details about how to use the repo, how to run, format and compile the code.

## Usage

- Code on a personal branch, then we can review before merging to main & cutdown on merge conflicts.

## Development Setup

> To be added

## Structure

```
README.md - Description of project
```
