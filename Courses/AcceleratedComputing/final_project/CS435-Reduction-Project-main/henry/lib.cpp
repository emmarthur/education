/*
Re-usable functions
*/
#define VERBOSE "-v"
#define ARG_LENGTH "-l"
#define HELP "-h"
#define SEED "-r"
#define FACTORIAL "-f"
#define RUNS "-n"
#define HEADER "-c"
#define MAX_DISPLAY_LEN 20
#include <time.h>
#include <string.h>
#include <cstdlib>
#include <cstdio>
#include <chrono>

#ifdef __THRUST__
#include <thrust/device_vector.h>
#include <thrust/reduce.h>
#endif

using ReductionFunction = void (*)(float* input, double* output, int size);

void randomData(float* array, int length)
{
  for (int i = 0; i < length; ++i)
  {
    array[i] = (float(std::rand()) / std::rand());
  }

}

void naturalNumberData(float* array, int length)
{
  for (int i = 0; i < length; ++i)
  {
    array[i] = float(i + 1); 
  }
}

void printArray(float* array, int length, bool newline = true)
{
  for (int j = 0; j < length; ++j)
  {
    printf("%.4f ", array[j]);
  }
  if (newline)
    printf("\n");
}


void printHelp(char** argv)
{
  printf("USAGE %s -l INT -s INT -n INT -v -c -h\n", argv[0]);
  printf("%s length: [0, 2**13] (default 32)\n", ARG_LENGTH);
  printf("%s random seed: [0, MAXINT] leave blank for sum of natural numbers\n", SEED);
  printf("%s number of runs: [1, MAXINT] takes the average of this many runs\n", RUNS);
  printf("%s verbose: print input and output values\n", VERBOSE);
  printf("%s header: print the CSV header & exit\n", HEADER);
  printf("%s help: print this message & exit\n", HELP);
}


struct cliOptions {
  int random_seed = -1;
  int length = 32;
  int num_runs = 1;
  bool verbose = false;
  bool factorial = false;
};

cliOptions parseCLI(int argc, char** argv)
{
  cliOptions opts;
  for (int i = 0; i < argc; i++)
  {
    if (strcmp(argv[i], HELP) == 0)
    {
      printHelp(argv);
      exit(1);
    }
    if (strcmp(argv[i], HEADER) == 0)
    {
  // ALGORITHM_NAME // DATA_LENGTH // DATA_BYTES // CPU_MS // STEADY_MS // CUDA_MS // NUMBER_OF_RUNS
      printf("ALGORITHM_NAME,DATA_LENGTH,DATA_BYTES,CPU_MS_AVG,STEADY_MS_AVG,CUDA_MS_AVG,NUMBER_OF_RUNS\n");
      exit(0);
    }
    if (strcmp(argv[i], VERBOSE) == 0)
      opts.verbose = true;
    else if (strcmp(argv[i], SEED) == 0 && i + 1 < argc)
    {
      opts.random_seed = atoi(argv[++i]);
    }
    else if (strcmp(argv[i], RUNS) == 0 && i + 1 < argc)
    {
      opts.num_runs = atoi(argv[++i]);
    }
    else if (strcmp(argv[i], ARG_LENGTH) == 0 && i + 1 < argc)
      opts.length = atoi(argv[++i]);
  }
  // if (opts.length == 0 || opts.length > 8192) {
  //   printf("Size \"%d\" is out of bounds, beyond 8192, overflow occurs in summation\n", opts.length);
  //   exit(1);
  // }
  if (opts.num_runs == 0)
  {
    printf("Number of runs is out of bounds\n");
    exit(1);
  }
  return opts;
};

double sumOfNaturalNumbers(int n)
{
  double size = static_cast<double>(n);
  return (size*(size+1.0f))/2.0f;
}

void functionHandler(int argc, char** argv, ReductionFunction reduction, 
    const char* name)
{
  float* array;
  double result;
  size_t array_size;
  clock_t cpu_start, cpu_end;
  double cpu_seconds;
  double cpu_total = 0;
  double steady_total = 0;
#if defined(__CUDACC__) && !defined(__THRUST__)
  float* input_d;
  double *output_d;
#endif
#ifdef __CUDACC__
  float cuda_ms = 0;
  float cuda_total = 0;
  cudaEvent_t cuda_start, cuda_stop;
  cudaEventCreate(&cuda_start);
  cudaEventCreate(&cuda_stop);
#endif
  cliOptions opts = parseCLI(argc, argv);

  array_size = opts.length*sizeof(float);
  array = (float*)malloc(array_size);
#if defined(__CUDACC__) && !defined(__THRUST__)
  cudaError_t err = cudaMalloc((void **) &input_d, array_size);
  if (err != cudaSuccess) {
    printf("%s in %s at line %d\n",
        cudaGetErrorString(err),
        __FILE__,
        __LINE__
    );
    exit(EXIT_FAILURE);
  }
  err = cudaMalloc((void **) &output_d, sizeof(double));
  if (err != cudaSuccess) {
    printf("%s in %s at line %d\n",
        cudaGetErrorString(err),
        __FILE__,
        __LINE__
    );
    exit(EXIT_FAILURE);
  }
#endif

  for (int i = 0; i < opts.num_runs; ++i)
  {
    if (opts.random_seed == -1)
      naturalNumberData(array, opts.length);
    else
    {
      srand(opts.random_seed);
      randomData(array, opts.length);
    }

    if (opts.verbose)
    {
      if (MAX_DISPLAY_LEN < opts.length)
      {
        printf("Input Array (beginning and end of %d total):\n", opts.length);
        printArray(array, 9, false);
        printf("[...] ");
        printArray(array+(opts.length-10), 10);
      }
      else
      {
        printf("Input Array:\n");
        printArray(array, opts.length);
      }

    }


    cpu_start = clock();
    const auto steady_start = std::chrono::steady_clock::now();
#if defined(__CUDACC__) && !defined(__THRUST__)
    cudaMemcpy(output_d, &result, sizeof(double), cudaMemcpyHostToDevice);
    cudaMemcpy(input_d, array, array_size, cudaMemcpyHostToDevice);
#elif defined(__CUDACC__) && defined(__THRUST__)
    thrust::device_vector<float> d_input(array, array+opts.length);
#endif
#ifdef __CUDACC__
    cudaEventRecord(cuda_start);
#endif

#if defined(__CUDACC__) && !defined(__THRUST__)
    reduction(input_d, output_d, opts.length);
#elif defined(__CUDACC__) && defined(__THRUST__)
    result = thrust::reduce(d_input.begin(), d_input.end(), (double) 0.0, thrust::plus<double>());
#else
    reduction(array, &result, opts.length);
#endif

    cpu_end = clock();
    const auto steady_end = std::chrono::steady_clock::now();
#ifdef __CUDACC__
    cudaEventRecord(cuda_stop);
    cudaEventSynchronize(cuda_stop);
    cudaEventElapsedTime(&cuda_ms, cuda_start, cuda_stop);
    cuda_total += cuda_ms;
#endif
#if defined(__CUDACC__) && !defined(__THRUST__)
    cudaMemcpy(&result, output_d, sizeof(double), cudaMemcpyDeviceToHost);
#endif
    cpu_seconds = 1000*(((double)(cpu_end - cpu_start)) / CLOCKS_PER_SEC);
    cpu_total += cpu_seconds;
    const std::chrono::duration<double> steady_time = steady_end - steady_start;
    steady_total += steady_time.count()*1000;

    if (opts.random_seed == -1)
    {
      double sum = sumOfNaturalNumbers(opts.length);
      if (result == sum && opts.verbose)
        printf("%f == %f", result, sum);
      else if (result != sum)
      {
        printf("ERROR: (result) %f != (correct) %f", result, sum);
        exit(1);
      }
    }
    else if (opts.verbose)
    {
      printf("result: %f", result);
    }

    if (opts.verbose)
    {
      printf("; cpu_ms: %f, steady_ms: %f", cpu_seconds, 1000*steady_time.count());
#ifdef __CUDACC__
      printf(" cuda_ms: %f", cuda_ms);
#endif
      printf("\n");
    }
  }

  // ALGORITHM_NAME // DATA_LENGTH // DATA_BYTES // CPU_MS // STEADY_MS // CUDA_MS // NUMBER_OF_RUNS
  printf(
    "%s,%d,%ld,%f,%f,%f,%d\n",
    name,
    opts.length,
    array_size,
    cpu_total/opts.num_runs,
    steady_total/opts.num_runs,
#ifdef __CUDACC__
    cuda_total/opts.num_runs,
#else
    -1.0f,
#endif
    opts.num_runs
  );

  free(array);
#if defined(__CUDACC__) && !defined(__THRUST__)
  cudaFree((void*) input_d);
  cudaFree((void*) output_d);
#endif
}
