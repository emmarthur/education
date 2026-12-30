// Common timing harness. Other authors' kernel bodies are linked unchanged.
#include "reduction_utils.cuh"

#include <errno.h>
#include <limits.h>
#include <math.h>
#include <unistd.h>

void simpleReduction(float *input, double *output, int length);
__global__ void SimpleSumReductionKernel(float *input);
__global__ void ReduceSequentialAddressingKernel(float *input);
__global__ void ReduceSharedFirstAddKernel(float *input, float *output);
__global__ void simpleParallelKernel(float *input, double *partials, int length);
__global__ void sumResults(double *partials, double *output, int length);
void launch_coarsened_1(reduction_contents *r);
void launch_coarsened_2(reduction_contents *r);
void launch_coarsened_8(reduction_contents *r);
void launch_coarsened_16(reduction_contents *r);

enum { CPU, DIVERGENT, SEQUENTIAL_ADDRESS, SHARED, HENRY, WARP, TWO_STAGE, ARBITRARY, COARSENED };
const char *names[] = {
	"sequential", "emmanuel_divergent", "emmanuel_sequential", "emmanuel_shared",
	"parallel_cuda", "warp_level", "two_stage_warp", "arbitrary_warp", "thread_coarsened"
};
const size_t sizes[] = {1024, 2048, 4096, 16384, 65536, 262144, 1048576};
const size_t coarse_sizes[] = {65536, 1048576, 16777216};
const int factors[] = {1, 2, 4, 8, 16};
#define WARMUP_RUNS 5

typedef struct {
	double total;
	double squares;
} timing_stats;

void launch_coarsened(reduction_contents *r, int factor) {
	switch (factor) {
	case 1: launch_coarsened_1(r); break;
	case 2: launch_coarsened_2(r); break;
	case 4: launch_thread_coarsened(r); break;
	case 8: launch_coarsened_8(r); break;
	case 16: launch_coarsened_16(r); break;
	default: fprintf(stderr, "Unsupported coarsening factor\n"); exit(EXIT_FAILURE);
	}
}

void launch_kernel(int algorithm, reduction_contents *r, double *partials,
                   double *output, int factor) {
	unsigned int threads = (unsigned int)(r->length / 2);
	unsigned int blocks = (unsigned int)((r->length + 2047) / 2048);
	switch (algorithm) {
	case DIVERGENT: SimpleSumReductionKernel<<<1, threads>>>(r->d_input); break;
	case SEQUENTIAL_ADDRESS: ReduceSequentialAddressingKernel<<<1, threads>>>(r->d_input); break;
	case SHARED: ReduceSharedFirstAddKernel<<<1, threads>>>(r->d_input, r->d_output); break;
	case WARP: launch_warp_level(r); break;
	case TWO_STAGE: launch_two_stage(r); break;
	case ARBITRARY: launch_arbitrary(r); break;
	case COARSENED: launch_coarsened(r, factor); break;
	case HENRY:
		simpleParallelKernel<<<blocks, 1024>>>(r->d_input, partials, (int)r->length);
		check_cuda(cudaGetLastError(), "Henry first kernel");
		sumResults<<<1, blocks>>>(partials, output, (int)r->length);
		break;
	}
	check_cuda(cudaGetLastError(), "launch comparison kernel");
}

void check_result(int algorithm, reduction_contents *r, double *output) {
	double sum;
	if (algorithm == HENRY) {
		check_cuda(cudaMemcpy(&sum, output, sizeof(sum), cudaMemcpyDeviceToHost), "read Henry sum");
	} else if (algorithm == DIVERGENT || algorithm == SEQUENTIAL_ADDRESS) {
		float value;
		check_cuda(cudaMemcpy(&value, r->d_input, sizeof(value), cudaMemcpyDeviceToHost), "read in-place sum");
		sum = value;
	} else {
		copy_output(r);
		sum = r->output;
	}
	if (sum != (double)r->length) {
		fprintf(stderr, "%s: expected %zu, got %.9g\n", names[algorithm], r->length, sum);
		exit(EXIT_FAILURE);
	}
}

void write_result(FILE *file, int algorithm, size_t length, int factor,
                  timing_stats stats, int runs) {
	int threads = algorithm == CPU ? 0 : algorithm == COARSENED ? COARSENED_BLOCK_DIM
	              : algorithm == HENRY || algorithm == ARBITRARY ? 1024 : (int)(length / 2);
	size_t chunk = algorithm == COARSENED ? 2 * (size_t)factor * threads : 2 * (size_t)threads;
	size_t blocks = threads ? (length + chunk - 1) / chunk : 0;
	double mean = stats.total / runs;
	double variance = runs > 1 ? (stats.squares - stats.total * mean) / (runs - 1) : 0.0;
	fprintf(file, "%s,%zu,%zu,%d,%zu,%.9f,%d,%zu,%s,%d,%.9f\n",
	        names[algorithm], length, length * sizeof(float), threads, blocks, mean,
	        runs, length, algorithm == CPU ? "CLOCK_MONOTONIC" : "CUDA_EVENT",
	        algorithm == COARSENED ? factor : 0, sqrt(fmax(0.0, variance)));
}

void measure(FILE *file, size_t length, const int *algorithms, const int *coarse_factors,
             int count, int runs) {
	reduction_contents r = {0};
	r.length = length;
	alloc_reduction(&r);
	fill_input(&r);
	double *partials, *output;
	size_t partial_bytes = ((length + 2047) / 2048) * sizeof(double);
	check_cuda(cudaMalloc((void **)&partials, partial_bytes), "allocate Henry partials");
	check_cuda(cudaMalloc((void **)&output, sizeof(double)), "allocate Henry sum");
	cuda_timer timer;
	create_timer(&timer);
	timing_stats stats[9] = {{0}};

	// Rotate the order between repetitions; discard the first five per configuration.
	for (int rep = -WARMUP_RUNS; rep < runs; rep++) {
		for (int offset = 0; offset < count; offset++) {
			int slot = (offset + rep + WARMUP_RUNS) % count;
			int algorithm = algorithms[slot];
			double ms;
			if (algorithm == CPU) {
				double sum;
				double begin = wall_time_ms();
				simpleReduction(r.input, &sum, (int)length);
				ms = wall_time_ms() - begin;
				if (sum != (double)length) exit(EXIT_FAILURE);
			} else {
				// Reset in-place inputs and scratch outside every timed interval.
				copy_input(&r);
				reset_output(&r);
				check_cuda(cudaMemset(partials, 0, partial_bytes), "reset Henry partials");
				check_cuda(cudaMemset(output, 0, sizeof(double)), "reset Henry sum");
				start_timer(&timer);
				launch_kernel(algorithm, &r, partials, output, coarse_factors[slot]);
				stop_timer(&timer);
				ms = elapsed_time(&timer);
				check_result(algorithm, &r, output);
			}
			if (rep >= 0) {
				stats[slot].total += ms;
				stats[slot].squares += ms * ms;
			}
		}
	}
	for (int slot = 0; slot < count; slot++) {
		write_result(file, algorithms[slot], length, coarse_factors[slot], stats[slot], runs);
	}
	free_timer(&timer);
	check_cuda(cudaFree(output), "free Henry sum");
	check_cuda(cudaFree(partials), "free Henry partials");
	free_reduction(&r);
}

FILE *open_csv(const char *directory, const char *name) {
	char path[PATH_MAX];
	if (snprintf(path, sizeof(path), "%s/%s", directory, name) >= (int)sizeof(path)) {
		fprintf(stderr, "Output path is too long\n");
		exit(EXIT_FAILURE);
	}
	FILE *file = fopen(path, "w");
	if (!file) { perror(path); exit(EXIT_FAILURE); }
	fprintf(file, "ALGORITHM_NAME,DATA_LENGTH,DATA_BYTES,BLOCK_DIM,GRID_DIM,MS_AVG,"
	              "NUMBER_OF_RUNS,SUM,TIMER,COARSE_FACTOR,MS_STDDEV\n");
	return file;
}

int main(int argc, char **argv) {
	int runs = 200;
	const char *directory = ".";
	int option;
	while ((option = getopt(argc, argv, "r:o:")) != -1) {
		switch (option) {
		case 'r': {
			char *end;
			errno = 0;
			long value = strtol(optarg, &end, 10);
			if (errno || end == optarg || *end || value < 1 || value > INT_MAX) return EXIT_FAILURE;
			runs = (int)value;
			break;
		}
		case 'o': directory = optarg; break;
		default: return EXIT_FAILURE;
		}
	}
	if (optind != argc) return EXIT_FAILURE;
	FILE *timings = open_csv(directory, "kernel_timings.csv");
	for (size_t index = 0; index < sizeof(sizes) / sizeof(*sizes); index++) {
		size_t length = sizes[index];
		const int small[] = {CPU, DIVERGENT, SEQUENTIAL_ADDRESS, SHARED, HENRY, WARP, TWO_STAGE, ARBITRARY, COARSENED};
		const int large[] = {CPU, HENRY, ARBITRARY, COARSENED};
		const int small_factors[] = {0, 0, 0, 0, 0, 0, 0, 0, 4};
		const int large_factors[] = {0, 0, 0, 4};
		measure(timings, length, length <= 2048 ? small : large,
		        length <= 2048 ? small_factors : large_factors, length <= 2048 ? 9 : 4, runs);
	}
	if (fclose(timings) != 0) { perror("close kernel timings"); return EXIT_FAILURE; }
	FILE *coarsening = open_csv(directory, "coarsening.csv");
	const int coarse_algorithms[] = {COARSENED, COARSENED, COARSENED, COARSENED, COARSENED};
	for (size_t index = 0; index < sizeof(coarse_sizes) / sizeof(*coarse_sizes); index++) {
		measure(coarsening, coarse_sizes[index], coarse_algorithms, factors, 5, runs);
	}
	if (fclose(coarsening) != 0) { perror("close coarsening timings"); return EXIT_FAILURE; }
	return EXIT_SUCCESS;
}
