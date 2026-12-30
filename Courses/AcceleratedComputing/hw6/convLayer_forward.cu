#include <stdio.h>
#include <stdlib.h>
#include <cuda_runtime.h>

#define TILE_WIDTH 16

__global__ void ConvLayerForward_Kernel(int C, int M,int W_grid, int K,
    int H, int W, int H_out, int W_out,
    float* X, float* F, float* Y) {
        int m = blockIdx.x;
        int h = (blockIdx.y / W_grid) * TILE_WIDTH + threadIdx.y;
        int w = (blockIdx.y % W_grid) * TILE_WIDTH + threadIdx.x;
        int n = blockIdx.z;
        if (h >= H_out || w >= W_out){
            return;
        }
        float acc = 0.;
        for (int c = 0; c < C; c++) {   // sum over all input feature maps
            for (int p = 0; p < K; p++){
                for (int q = 0; q < K; q++){
                    int x_idx = n * C * H * W + c * H * W + (h + p) * W + (w + q);
                    int f_idx = m * C * K * K + c * K * K + p * K + q;
                    acc += X[x_idx] * F[f_idx];
                }

            }   // loop over KxK filter
        }
        Y[n * M * H_out * W_out + m * H_out * W_out + h * W_out + w] = acc;
}

int main(void) {
    int N = 1;   // batch size: 1 sample (non-batched, like Problem 1)
    int M = 2;   // number of output feature maps (lecture: # output maps)
    int C = 3;   // number of input feature maps (channels in X)
    int H = 32;   // height of each input feature map (power of 2; HW6)
    int W = 32;   // width of each input feature map (power of 2; HW6)
    int K = 5;   // height and width of each 2D filter (K×K)
    int H_out = H - K + 1;
    int W_out = W - K + 1;
    size_t nX = (size_t)N * C * H * W;
    size_t nF = (size_t)M * C * K * K;
    size_t nY = (size_t)N * M * H_out * W_out;
    float* h_X = (float*)malloc(nX * sizeof(float));
    float* h_F = (float*)malloc(nF * sizeof(float));
    float* h_Y = (float*)malloc(nY * sizeof(float));
    if (!h_X || !h_F || !h_Y) {
        fprintf(stderr, "host malloc failed\n");
        return 1;
    }

    for (size_t i = 0; i < nX; i++) {
        h_X[i] = 1.0f;
    }
    for (size_t i = 0; i < nF; i++) {
        h_F[i] = 1.0f;
    }

    int W_grid = W_out / TILE_WIDTH;
    int H_grid = H_out / TILE_WIDTH;
    int T = H_grid * W_grid;
    dim3 blockDim(TILE_WIDTH, TILE_WIDTH, 1);
    dim3 gridDim(M, T, N);

    float *d_X = NULL, *d_F = NULL, *d_Y = NULL;
    cudaError_t err = cudaMalloc((void**)&d_X, nX * sizeof(float));
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaMalloc d_X failed\n");
        return 1;
    }
    err = cudaMalloc((void**)&d_F, nF * sizeof(float));
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaMalloc d_F failed\n");
        return 1;
    }
    err = cudaMalloc((void**)&d_Y, nY * sizeof(float));
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaMalloc d_Y failed\n");
        return 1;
    }

    err = cudaMemcpy(d_X, h_X, nX * sizeof(float), cudaMemcpyHostToDevice);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaMemcpy X failed\n");
        return 1;
    }
    err = cudaMemcpy(d_F, h_F, nF * sizeof(float), cudaMemcpyHostToDevice);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaMemcpy F failed\n");
        return 1;
    }

    cudaEvent_t start, stop;
    err = cudaEventCreate(&start);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaEventCreate start failed\n");
        return 1;
    }
    err = cudaEventCreate(&stop);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaEventCreate stop failed\n");
        return 1;
    }

    err = cudaEventRecord(start);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaEventRecord start failed\n");
        return 1;
    }
    ConvLayerForward_Kernel<<<gridDim, blockDim>>>(
        C, M, W_grid, K, H, W, H_out, W_out, d_X, d_F, d_Y);
    err = cudaGetLastError();
    if (err != cudaSuccess) {
        fprintf(stderr, "kernel launch failed\n");
        return 1;
    }
    err = cudaEventRecord(stop);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaEventRecord stop failed\n");
        return 1;
    }
    err = cudaEventSynchronize(stop);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaEventSynchronize failed\n");
        return 1;
    }
    float kernel_ms = 0.0f;
    err = cudaEventElapsedTime(&kernel_ms, start, stop);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaEventElapsedTime failed\n");
        return 1;
    }
    printf("ConvLayerForward_Kernel time: %.3f ms (cudaEvent)\n", kernel_ms);

    cudaEventDestroy(start);
    cudaEventDestroy(stop);

    err = cudaMemcpy(h_Y, d_Y, nY * sizeof(float), cudaMemcpyDeviceToHost);
    if (err != cudaSuccess) {
        fprintf(stderr, "cudaMemcpy Y failed\n");
        return 1;
    }

    printf("Y: %f\n", h_Y[0]);

    cudaFree(d_X);
    cudaFree(d_F);
    cudaFree(d_Y);
    free(h_X);
    free(h_F);
    free(h_Y);

    return 0;
}