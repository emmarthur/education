#include "reduction_utils.cuh"

__global__ void twoStageWarpLevelSumReductionKernel(float *input, float *output) {
	unsigned int t = threadIdx.x;
	float partialSum = input[t] + input[t + blockDim.x];
	partialSum = warp_reduce(partialSum);

	__shared__ float partialSums_s[MAX_BLOCK_DIM / WARP_SIZE];

	if (laneIdx() == 0) {
		partialSums_s[warpIdx()] = partialSum;
	}

	__syncthreads();

	if (warpIdx() == 0) {
		float partialSum = t < blockDim.x / WARP_SIZE ? partialSums_s[t] : 0.f;
		partialSum = warp_reduce(partialSum);

		if (threadIdx.x == 0) {
			*output = partialSum;
		}
	}
}

void launch_two_stage(reduction_contents *r) {
	dim3 dimGrid(1, 1, 1);
	dim3 dimBlock(r->length / 2, 1, 1);
	twoStageWarpLevelSumReductionKernel<<<dimGrid, dimBlock>>>(r->d_input, r->d_output);
	check_cuda(cudaGetLastError(), "launch two-stage warp reduction");
}
