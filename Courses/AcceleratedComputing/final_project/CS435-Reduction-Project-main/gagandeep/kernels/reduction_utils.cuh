#pragma once

#include <cuda_runtime.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>

#define WARP_SIZE 32
#define MAX_BLOCK_DIM 1024
#define ARBITRARY_BLOCK_DIM 1024
#define COARSENED_BLOCK_DIM 1024
#ifndef COARSENED_COARSE_FACTOR
#define COARSENED_COARSE_FACTOR 4
#endif

typedef struct {
	size_t length;
	int runs;
	int arbitrary;
	int coarsened;
} reduction_options;

typedef struct {
	float *input;
	float output;
	float *d_input;
	float *d_output;
	size_t length;
} reduction_contents;

typedef struct {
	cudaEvent_t begin;
	cudaEvent_t end;
} cuda_timer;

void check_cuda(cudaError_t status, const char *operation);
void parse_options(int argc, char **argv, reduction_options *options);
void alloc_reduction(reduction_contents *r);
void fill_input(reduction_contents *r);
void copy_input(const reduction_contents *r);
void reset_output(const reduction_contents *r);
void copy_output(reduction_contents *r);
void free_reduction(reduction_contents *r);

void create_timer(cuda_timer *timer);
void start_timer(const cuda_timer *timer);
void stop_timer(const cuda_timer *timer);
float elapsed_time(const cuda_timer *timer);
void free_timer(const cuda_timer *timer);

void launch_warp_level(reduction_contents *r);
void launch_two_stage(reduction_contents *r);
void launch_arbitrary(reduction_contents *r);
void launch_thread_coarsened(reduction_contents *r);

double wall_time_ms(void);
void print_header(void);
void print_result(const char *name, const reduction_contents *r, int block_dim,
                  size_t grid_dim, double ms, int runs, double sum,
                  const char *timer);

__device__ unsigned int blockIndex(void);
__device__ float warp_reduce(float value);

static __device__ inline unsigned int warpIdx(void) {
	return threadIdx.x / WARP_SIZE;
}

static __device__ inline unsigned int laneIdx(void) {
	return threadIdx.x % WARP_SIZE;
}
