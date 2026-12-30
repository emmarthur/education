#include "reduction_utils.cuh"

#define BLOCK_DIM ARBITRARY_BLOCK_DIM

__global__ void arbitrarySumReductionKernel(float *input, float *output, size_t n) {
	size_t segment = 2 * (size_t)blockDim.x * blockIndex();
	size_t i = segment + threadIdx.x;
	size_t j = i + blockDim.x;
	float partialSum = (i < n ? input[i] : 0.0f) +
	                   (j < n ? input[j] : 0.0f);
	partialSum = warp_reduce(partialSum);

	__shared__ float partialSums_s[BLOCK_DIM / WARP_SIZE];

	if (laneIdx() == 0) {
		partialSums_s[warpIdx()] = partialSum;
	}

	__syncthreads();

	if (threadIdx.x < WARP_SIZE) {
		float partialSum = threadIdx.x < BLOCK_DIM / WARP_SIZE
		                       ? partialSums_s[threadIdx.x]
		                       : 0.f;
		partialSum = warp_reduce(partialSum);

		if (threadIdx.x == 0) {
			atomicAdd(output, partialSum);
		}
	}
}

void launch_arbitrary(reduction_contents *r) {
	const int elementsPerBlock = 2 * BLOCK_DIM;
	const size_t blocks = (r->length + elementsPerBlock - 1) / elementsPerBlock;
	dim3 dimGrid(blocks, 1, 1);
	dim3 dimBlock(BLOCK_DIM, 1, 1);
	arbitrarySumReductionKernel<<<dimGrid, dimBlock>>>(r->d_input, r->d_output,
	                                                  r->length);
	check_cuda(cudaGetLastError(), "launch arbitrary-sized reduction");
}
