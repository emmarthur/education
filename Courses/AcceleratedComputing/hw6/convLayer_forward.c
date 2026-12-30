#define _POSIX_C_SOURCE 199309L

#include <stdio.h>
#include <stdlib.h>
#include <time.h>

static double seconds_now(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec + (double)ts.tv_nsec / 1e9;
}

void convLayer_forward(int M, int C, int H, int W, int K,
                       float* X, float* F, float* Y) {
    int H_out = H - K + 1;
    int W_out = W - K + 1;
#pragma acc kernels
    for (int m = 0; m < M; m++)
        for (int h = 0; h < H_out; h++)
            for (int w = 0; w < W_out; w++) {
                Y[m * H_out * W_out + h * W_out + w] = 0;
                for (int c = 0; c < C; c++)
                    for (int p = 0; p < K; p++)
                        for (int q = 0; q < K; q++)
                            Y[m * H_out * W_out + h * W_out + w] +=
                                X[c * H * W + (h + p) * W + (w + q)] *
                                F[m * C * K * K + c * K * K + p * K + q];
            }
}

int main(void) {
    int M = 2;
    int C = 3;
    int H = 32;
    int W = 32;
    int K = 5;
    int H_out = H - K + 1;
    int W_out = W - K + 1;

    size_t nX = (size_t)C * H * W;
    size_t nF = (size_t)M * C * K * K;
    size_t nY = (size_t)M * H_out * W_out;

    float* X = (float*)malloc(nX * sizeof(float));
    float* F = (float*)malloc(nF * sizeof(float));
    float* Y = (float*)malloc(nY * sizeof(float));

    if (!X || !F || !Y) {
        return 1;
    }

    for (size_t i = 0; i < nX; i++) {
        X[i] = 1.0f;
    }
    for (size_t i = 0; i < nF; i++) {
        F[i] = 1.0f;
    }

    double t0 = seconds_now();
    convLayer_forward(M, C, H, W, K, X, F, Y);
    double t1 = seconds_now();
    printf("convLayer_forward time: %.6f s\n", t1 - t0);
    printf("Y: %f\n", Y[0]);

    free(X);
    free(F);
    free(Y);

    return 0;
}