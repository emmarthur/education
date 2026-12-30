#include "reduction_utils.cuh"

#include <errno.h>
#include <limits.h>
#include <time.h>
#include <unistd.h>

__device__ unsigned int blockIndex(void) { return blockIdx.x; }

__device__ float warp_reduce(float value) {
	for (int stride = WARP_SIZE / 2; stride > 0; stride /= 2) {
		value += __shfl_down_sync(0xffffffff, value, stride);
	}
	return value;
}

void check_cuda(cudaError_t status, const char *operation) {
	if (status != cudaSuccess) {
		fprintf(stderr, "%s: %s\n", operation, cudaGetErrorString(status));
		exit(EXIT_FAILURE);
	}
}

int parse_number(const char *text, const char *option) {
	char *end;
	errno = 0;
	long value = strtol(text, &end, 10);
	if (end == text || *end != '\0' || errno == ERANGE || value < 1 || value > INT_MAX) {
		fprintf(stderr, "%s must be a positive integer no greater than %d\n",
		        option, INT_MAX);
		exit(EXIT_FAILURE);
	}
	return (int)value;
}

void parse_options(int argc, char **argv, reduction_options *options) {
	options->length = 1024;
	options->runs = 100;
	options->arbitrary = 0;
	options->coarsened = 0;
	opterr = 0;
	int option;
	while ((option = getopt(argc, argv, ":s:r:atch")) != -1) {
		switch (option) {
		case 's':
			options->length = (size_t)parse_number(optarg, "-s");
			break;
		case 'r':
			options->runs = parse_number(optarg, "-r");
			break;
		case 'a':
			options->arbitrary = 1;
			break;
		case 't':
			options->coarsened = 1;
			break;
		case 'c':
			print_header();
			exit(EXIT_SUCCESS);
		case 'h':
			printf("Usage: %s [-a | -t] [-s elements] [-r runs] [-c] [-h]\n", argv[0]);
			printf("  -s elements: at least 1024 and divisible by 1024 (default 1024)\n");
			printf("  -r runs: positive number of timed repetitions (default 100)\n");
			printf("  -a: run arbitrary-sized and thread-coarsened kernels\n");
			printf("  -t: run only the thread-coarsened kernel and CPU workload\n");
			printf("      Without either flag, run both single-block kernels at 1024 or 2048 elements\n");
			printf("  -c: print the CSV header and exit\n");
			exit(EXIT_SUCCESS);
		case ':':
			fprintf(stderr, "Option -%c requires a value\n", optopt);
			exit(EXIT_FAILURE);
		default:
			fprintf(stderr, "Unknown option -%c. Use -h for help.\n", optopt);
			exit(EXIT_FAILURE);
		}
	}
	if (optind != argc || options->length < 1024 || options->length % 1024 != 0) {
		fprintf(stderr, "Use -s with at least 1024 elements, divisible by 1024\n");
		exit(EXIT_FAILURE);
	}
	if (options->arbitrary && options->coarsened) {
		fprintf(stderr, "Choose either -a or -t, not both\n");
		exit(EXIT_FAILURE);
	}
	if (!options->arbitrary && !options->coarsened && options->length > 2 * MAX_BLOCK_DIM) {
		fprintf(stderr, "Single-block sizes are 1024 or 2048; use -a or -t for larger inputs\n");
		exit(EXIT_FAILURE);
	}
}

void alloc_reduction(reduction_contents *r) {
	if (r->length == 0 || r->length > SIZE_MAX / sizeof(*r->input)) {
		fprintf(stderr, "Invalid reduction input length: %zu\n", r->length);
		exit(EXIT_FAILURE);
	}
	size_t size = r->length * sizeof(*r->input);
	r->input = (float *)malloc(size);
	if (!r->input) {
		fprintf(stderr, "Malloc failed. Exiting program.\n");
		exit(EXIT_FAILURE);
	}
	check_cuda(cudaMalloc((void **)&r->d_input, size), "allocate device input");
	check_cuda(cudaMalloc((void **)&r->d_output, sizeof(*r->d_output)),
	           "allocate device output");
}

void fill_input(reduction_contents *r) {
	for (size_t i = 0; i < r->length; i++) {
		r->input[i] = 1.f;
	}
	r->output = 0.f;
	copy_input(r);
	reset_output(r);
}

void copy_input(const reduction_contents *r) {
	size_t size = r->length * sizeof(*r->input);
	check_cuda(cudaMemcpy(r->d_input, r->input, size, cudaMemcpyHostToDevice),
	           "copy input to device");
}

void reset_output(const reduction_contents *r) {
	check_cuda(cudaMemset(r->d_output, 0, sizeof(*r->d_output)), "zero device output");
}

void copy_output(reduction_contents *r) {
	check_cuda(cudaMemcpy(&r->output, r->d_output, sizeof(r->output),
	                      cudaMemcpyDeviceToHost), "copy output to host");
}

void free_reduction(reduction_contents *r) {
	if (r->input) {
		free(r->input);
		r->input = NULL;
	}
	if (r->d_input) {
		check_cuda(cudaFree(r->d_input), "free device input");
		r->d_input = NULL;
	}
	if (r->d_output) {
		check_cuda(cudaFree(r->d_output), "free device output");
		r->d_output = NULL;
	}
}

void create_timer(cuda_timer *timer) {
	check_cuda(cudaEventCreate(&timer->begin), "create start event");
	check_cuda(cudaEventCreate(&timer->end), "create stop event");
}

void start_timer(const cuda_timer *timer) {
	check_cuda(cudaEventRecord(timer->begin), "record start event");
}

void stop_timer(const cuda_timer *timer) {
	check_cuda(cudaEventRecord(timer->end), "record stop event");
}

float elapsed_time(const cuda_timer *timer) {
	float ms;
	check_cuda(cudaEventSynchronize(timer->end), "wait for stop event");
	check_cuda(cudaEventElapsedTime(&ms, timer->begin, timer->end), "read CUDA event time");
	return ms;
}

void free_timer(const cuda_timer *timer) {
	check_cuda(cudaEventDestroy(timer->begin), "destroy start event");
	check_cuda(cudaEventDestroy(timer->end), "destroy stop event");
}

double wall_time_ms(void) {
	struct timespec now;
	if (clock_gettime(CLOCK_MONOTONIC, &now) != 0) {
		perror("clock_gettime");
		exit(EXIT_FAILURE);
	}
	return now.tv_sec * 1000.0 + now.tv_nsec / 1000000.0;
}

void print_header(void) {
	printf("ALGORITHM_NAME,DATA_LENGTH,DATA_BYTES,BLOCK_DIM,GRID_DIM,"
	       "MS_AVG,NUMBER_OF_RUNS,SUM,TIMER\n");
}

void print_result(const char *name, const reduction_contents *r, int block_dim,
                  size_t grid_dim, double ms, int runs, double sum,
                  const char *timer) {
	printf("%s,%zu,%zu,%d,%zu,%.9f,%d,%.9g,%s\n", name, r->length,
	       r->length * sizeof(*r->input), block_dim, grid_dim, ms, runs, sum, timer);
}
