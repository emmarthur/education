NVCC = nvcc
NVCCFLAGS = -arch=sm_86 -lineinfo
CXX = g++
PYTHON = python3

TARGETS = reduction_bench.out
SOURCES = benchmark.cu reduction_utils.cu warp_level_primitives.cu two_stage_warp_primitive.cu arbitary_sized_reduction.cu thread_coarsened.cu
OBJECTS = sequential_reference.o sequential_lib.o

RUNS = 100
BLOCK_SIZES = 1024 2048
SIZES = 1024 2048 4096 16384 65536 262144 1048576
BLOCK_RESULTS = ../results/data/block_measurements.csv
ARBITRARY_RESULTS = ../results/data/arbitrary_measurements.csv
COARSENED_RESULTS = ../results/data/coarsened_measurements.csv
COMPARISON_RUNS = 200
COMPARISON_DATA = ../results/data/comparison
COMPARISON_RESULTS = ../results/comparison

all: $(TARGETS)

reduction_bench.out: $(SOURCES) reduction_utils.cuh $(OBJECTS)
	$(NVCC) $(NVCCFLAGS) -rdc=true -o $@ $(SOURCES) $(OBJECTS)

sequential_reference.o: ../../henry/sequential.cpp ../../henry/lib.h
	$(CXX) -O2 -Wno-return-type -Dmain=henry_sequential_main -c ../../henry/sequential.cpp -o $@

sequential_lib.o: ../../henry/lib.cpp
	$(CXX) -O2 -c ../../henry/lib.cpp -o $@

block: all
	@mkdir -p "$(dir $(BLOCK_RESULTS))"
	@./reduction_bench.out -c > $(BLOCK_RESULTS)
	@for size in $(BLOCK_SIZES); do \
		./reduction_bench.out -s $$size -r $(RUNS) >> $(BLOCK_RESULTS) || exit $$?; \
	done
	@cat $(BLOCK_RESULTS)
	@echo "Saved benchmark data to $(BLOCK_RESULTS)"

arbitrary: all
	@mkdir -p "$(dir $(ARBITRARY_RESULTS))"
	@./reduction_bench.out -c > $(ARBITRARY_RESULTS)
	@for size in $(SIZES); do \
		./reduction_bench.out -a -s $$size -r $(RUNS) >> $(ARBITRARY_RESULTS) || exit $$?; \
	done
	@cat $(ARBITRARY_RESULTS)
	@echo "Saved benchmark data to $(ARBITRARY_RESULTS)"

coarsened: all
	@mkdir -p "$(dir $(COARSENED_RESULTS))"
	@./reduction_bench.out -c > $(COARSENED_RESULTS)
	@for size in $(SIZES); do \
		./reduction_bench.out -t -s $$size -r $(RUNS) >> $(COARSENED_RESULTS) || exit $$?; \
	done
	@cat $(COARSENED_RESULTS)
	@echo "Saved benchmark data to $(COARSENED_RESULTS)"

comparison-data:
	$(PYTHON) ../visualizations/collect_comparison.py --runs $(COMPARISON_RUNS) --output-dir "$(COMPARISON_DATA)" --nvcc "$(NVCC)" --cxx "$(CXX)" --nvcc-flags="$(NVCCFLAGS) -rdc=true"

comparison-plots:
	$(PYTHON) ../visualizations/comparison_plots.py --data-dir "$(COMPARISON_DATA)" --output-dir "$(COMPARISON_RESULTS)"

comparison: comparison-data
	$(PYTHON) ../visualizations/comparison_plots.py --data-dir "$(COMPARISON_DATA)" --output-dir "$(COMPARISON_RESULTS)"

clean:
	rm -f $(TARGETS) $(OBJECTS)

.PHONY: all block arbitrary coarsened comparison-data comparison-plots comparison clean
