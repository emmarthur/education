// PMPP Fig. 7.9 - 3D convolution constant  memory kernel 

#include <stdio.h>
#include <cuda_runtime.h>
#include <stdlib.h>

#define FILTER_RADIUS 5
__constant__ float F[(2 * FILTER_RADIUS + 1) * (2 * FILTER_RADIUS + 1) * (2 * FILTER_RADIUS + 1)];

__global__ void convolution_3D_const_mem_kernel(float *N, float *P,
  int r, int width, int height, int depth) {
  int fSize = 2 * r + 1;
  int xySize = width * height;
  int outCol = blockIdx.x * blockDim.x + threadIdx.x;
  int outRow = blockIdx.y * blockDim.y + threadIdx.y;
  int outDepth = blockIdx.z * blockDim.z + threadIdx.z;
  if (outRow >= height || outCol >= width || outDepth >= depth) return;
  float Pvalue = 0.0f;
  for (int fDepth = 0; fDepth < 2 * r + 1; fDepth++) {
    for (int fRow = 0; fRow < 2 * r + 1; fRow++) {
      for (int fCol = 0; fCol < 2 * r + 1; fCol++) {
        int inRow = outRow - r + fRow;
        int inCol = outCol - r + fCol;
        int inDepth = outDepth - r + fDepth;
        if (inRow >= 0 && inRow < height && inCol >= 0 && inCol < width && inDepth >= 0 && inDepth < depth) {
          Pvalue += F[fDepth * fSize * fSize + fRow * fSize + fCol] * N[inDepth * xySize + inRow * width + inCol];
        }
      }
    }
  }
  P[outDepth * xySize + outRow * width + outCol] = Pvalue;
}

int main() {
  int width = 10;
  int height = 10;
  int depth = 10;
  int r = 1;

  int filterSize = 2*r+1;
  int nElems = width * height * depth;
  int mElems = filterSize * filterSize * filterSize;
  int xySize = width * height;

  float *h_N = (float *)malloc(nElems * sizeof(float));
  float *h_F = (float *)malloc(mElems * sizeof(float));
  float *h_P = (float *)malloc(nElems * sizeof(float));
  float *d_N;
  cudaMalloc((void **)&d_N, nElems * sizeof(float));
  float *d_P;
  cudaMalloc((void **)&d_P, nElems * sizeof(float));

  for (int dep = 0; dep < depth; dep++) {
    for (int row = 0; row < height; row++) {
      for (int col = 0; col < width; col++) {
        h_N[dep * xySize + row * width + col] = (float)(row + col + dep);
      }
    }
  }

  printf("N (%d x %d x %d):\n", width, height, depth);
  for (int dep = 0; dep < depth; dep++) {
    printf("  dep %d:\n", dep);
    for (int row = 0; row < height; row++) {
      for (int col = 0; col < width; col++) {
        printf("%6.1f ", h_N[dep * xySize + row * width + col]);
      }
    printf("\n");
    }
  }

  cudaMemcpy(d_N, h_N, nElems * sizeof(float), cudaMemcpyHostToDevice);

  for (int i = 0; i < mElems; i++) {
    h_F[i] = 1.0f;
  }
  
  printf("F (%d x %d x %d):\n", filterSize, filterSize, filterSize);
  for (int fDepth = 0; fDepth < filterSize; fDepth++) {
    printf("  fDepth %d:\n", fDepth);
    for (int fRow = 0; fRow < filterSize; fRow++) {
      for (int fCol = 0; fCol < filterSize; fCol++) {
        printf("%4.0f ", h_F[fDepth * filterSize * filterSize + fRow * filterSize + fCol]);
      }
      printf("\n");
    }
  }

  cudaMemcpyToSymbol(F, h_F, mElems * sizeof(float));
  dim3 blockDim(4, 4, 4);
  dim3 gridDim((width + blockDim.x - 1) / blockDim.x,
             (height + blockDim.y - 1) / blockDim.y, 
             (depth + blockDim.z - 1) / blockDim.z);
  convolution_3D_const_mem_kernel<<<gridDim, blockDim>>>(d_N, d_P, r, width, height, depth);
  cudaDeviceSynchronize();
  cudaMemcpy(h_P, d_P, nElems * sizeof(float), cudaMemcpyDeviceToHost);
  printf("P (%d x %d x %d):\n", width, height, depth);
  for (int dep = 0; dep < depth; dep++) {
    printf("  dep %d:\n", dep);
    for (int row = 0; row < height; row++) {
      for (int col = 0; col < width; col++) {
        printf("%4.0f ", h_P[dep * xySize + row * width + col]);
      }
      printf("\n");
    }
    printf("\n");
  }

  cudaFree(d_N);
  cudaFree(d_P);
  free(h_N);
  free(h_F);
  free(h_P);
  return 0;
}