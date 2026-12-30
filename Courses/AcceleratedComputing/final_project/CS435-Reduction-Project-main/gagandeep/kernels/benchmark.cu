#include "reduction_utils.cuh"

void simpleReduction(float *input, double *output, int size);

#define WARMUP_RUNS 5

void check_sum(double sum, const reduction_contents *r, const char *name) {
	if (sum != (double)r->length) {
		fprintf(stderr, "%s: expected sum %zu, got %.9g\n", name, r->length,
		        sum);
		exit(EXIT_FAILURE);
	}
}

void benchmark_cpu(reduction_contents *r, int runs) {
	double sum = 0.0;
	for (int i = 0; i < WARMUP_RUNS; i++) {
		simpleReduction(r->input, &sum, (int)r->length);
	}
	double total_ms = 0.0;
	for (int i = 0; i < runs; i++) {
		double begin = wall_time_ms();
		simpleReduction(r->input, &sum, (int)r->length);
		total_ms += wall_time_ms() - begin;
		check_sum(sum, r, "sequential");
	}
	print_result("sequential", r, 0, 0, total_ms / runs, runs, sum,
	             "CLOCK_MONOTONIC");
}

void benchmark_gpu(reduction_contents *r, int runs, const char *name,
                   int block_dim, size_t grid_dim,
                   void (*launch)(reduction_contents *)) {
	for (int i = 0; i < WARMUP_RUNS; i++) {
		reset_output(r);
		launch(r);
	}
	check_cuda(cudaDeviceSynchronize(), "wait for warm-up kernels");

	cuda_timer timer;
	create_timer(&timer);
	double total_ms = 0.0;
	for (int i = 0; i < runs; i++) {
		reset_output(r);
		start_timer(&timer);
		launch(r);
		stop_timer(&timer);
		total_ms += elapsed_time(&timer);
		copy_output(r);
		check_sum(r->output, r, name);
	}
	print_result(name, r, block_dim, grid_dim, total_ms / runs, runs, r->output,
	             "CUDA_EVENT");
	free_timer(&timer);
}

int main(int argc, char **argv) {
	reduction_options options;
	parse_options(argc, argv, &options);
	reduction_contents contents = {0};
	contents.length = options.length;
	alloc_reduction(&contents);
	fill_input(&contents);

	benchmark_cpu(&contents, options.runs);
	if (options.arbitrary) {
		size_t elementsPerBlock = 2 * (size_t)ARBITRARY_BLOCK_DIM;
		size_t blocks = (contents.length + elementsPerBlock - 1) / elementsPerBlock;
		benchmark_gpu(&contents, options.runs, "arbitrary_warp",
		              ARBITRARY_BLOCK_DIM, blocks, launch_arbitrary);
	}
	if (options.arbitrary || options.coarsened) {
		size_t elementsPerBlock = (size_t)COARSENED_COARSE_FACTOR * 2 * COARSENED_BLOCK_DIM;
		size_t blocks = (contents.length + elementsPerBlock - 1) / elementsPerBlock;
		benchmark_gpu(&contents, options.runs, "thread_coarsened",
		              COARSENED_BLOCK_DIM, blocks, launch_thread_coarsened);
	} else {
		int block_dim = (int)(contents.length / 2);
		benchmark_gpu(&contents, options.runs, "warp_level", block_dim, 1,
		              launch_warp_level);
		benchmark_gpu(&contents, options.runs, "two_stage_warp", block_dim, 1,
		              launch_two_stage);
	}

	free_reduction(&contents);
	return EXIT_SUCCESS;
}
