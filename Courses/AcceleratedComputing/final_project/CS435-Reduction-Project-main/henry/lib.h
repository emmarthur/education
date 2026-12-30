void randomData(float* array, int length);
void printArray(float* array, int length, bool newline = true);
void printHelp(char** argv);
using ReductionFunction = void (*)(float* input, double* output, int size);
void functionHandler(int argc, char** argv, ReductionFunction, const char* name);
