/*
SUBMIT: attach your source code file to your submission email
Using the example code for Vector Addition as a guide, write a variation of vector addition
in which each thread computes two elements in the answer array, rather than one.
• Write two versions of the vector addition function: one for the host and one for the
device.
• You will have to write a main that allocates vectors on host and device, fills the
starting host vectors with values and copies them to the device, calls the host
function, launches the device kernel, and prints the results to stdout.
*/

#include <stdio.h>
#include <stdlib.h>
#include <math.h>
#include <cuda_runtime.h>

__global__
void vecAddkernel(float* A_d, float* B_d, float* C_d, int n) 
{ int i = threadIdx.x + blockDim.x * blockIdx.x; 
    if(i<n-1 && i%2 == 0){    /*for even number of elements*/
        C_d[i] = A_d[i] + B_d[i]; 
        C_d[i+1] = A_d[i+1] + B_d[i+1];
    }
    if (i == n-1 && i%2 == 0){
        C_d[i] = A_d[i] + B_d[i];
    }
}

void vecAddDevice(float* A_d, float* B_d, float* C_d, int n){
    vecAddkernel<<<ceil(n/256.0), 256>>>(A_d, B_d, C_d, n);
}
void vecAddHost(float* h_A, float* h_B, float* h_C, int n){
    for(int i = 0; i+1 < n; i+=2){
        if(i<n-1 && i%2 == 0){
            h_C[i] = h_A[i] + h_B[i];
            h_C[i+1] = h_A[i+1] + h_B[i+1];
        }
    }
    if (n%2 != 0){
        h_C[n-1] = h_A[n-1] + h_B[n-1];
    }
}
void initVector(float* vec, int n){
    for(int i = 0; i < n; i++){
        vec[i] = i;
    }
}

int main(int argc, char** argv){
    int n = 2500;
    float* A_h = (float*)malloc(n * sizeof(float));
    float* B_h = (float*)malloc(n * sizeof(float));
    float* C_h = (float*)malloc(n * sizeof(float));
    initVector(A_h, n);
    initVector(B_h, n);
    float* A_d, *B_d, *C_d;
    cudaMalloc((void**)&A_d, n * sizeof(float));
    cudaMalloc((void**)&B_d, n * sizeof(float));
    cudaMalloc((void**)&C_d, n * sizeof(float));
    cudaMemcpy(A_d, A_h, n * sizeof(float), cudaMemcpyHostToDevice);
    cudaMemcpy(B_d, B_h, n * sizeof(float), cudaMemcpyHostToDevice);
    vecAddHost(A_h, B_h, C_h, n);
    vecAddDevice(A_d, B_d, C_d, n);
    cudaMemcpy(C_h, C_d, n * sizeof(float), cudaMemcpyDeviceToHost);
    printf("Vector addition results:\n");
    for(int i = 0; i < n; i++){
        printf("%f + %f = %f\n", A_h[i], B_h[i], C_h[i]);
    }
    free(A_h);
    free(B_h);
    free(C_h);
    cudaFree(A_d);
    cudaFree(B_d);
    cudaFree(C_d);
    return 0;
}