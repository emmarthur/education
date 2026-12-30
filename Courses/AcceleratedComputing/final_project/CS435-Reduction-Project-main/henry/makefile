CXX = g++
CU = nvcc

%.o: %.c
	$(CXX) -c $< -o $@

lib.cu: lib.cpp
	cp $^ $@

parallel.out: parallel.cu lib.cu
	$(CU) -D__CUDACC__ $^ -o $@

thrust_reduce.out: thrust_reduce.cu lib.cu
	$(CU) -D__CUDACC__ -D__THRUST__ $^ -o $@

sequential.out: lib.o sequential.o
	$(CXX) $^ -o $@

std_reduce.out: lib.o std_reduce.o
	$(CXX) $^ -o $@

std_accumulate.out: lib.o std_accumulate.o
	$(CXX) $^ -o $@

all: std_accumulate.out std_reduce.out sequential.out thrust_reduce.out parallel.out

clean:
	rm -f *.o *.out lib.cu


sequential_timings: sequential.out
	@echo "Running $^: 2**16"
	time ./$^ -l 65536
	@echo "2**18"
	time ./$^ -l 262144
	@echo "2**20"
	time ./$^ -l 1048576
	@echo "2**22"
	time ./$^ -l 4194304
	@echo "2**24"
	time ./$^ -l 16777216
	@echo "2**26"
	time ./$^ -l 268435456
	@echo "2**28"
	time ./$^ -l 536870912
	@echo "2**30"
	time ./$^ -l 1073741824

reduce_timings: reduce.out
	@echo "Running $^: 2**16"
	time ./$^ -l 65536
	@echo "2**18"
	time ./$^ -l 262144
	@echo "2**20"
	time ./$^ -l 1048576
	@echo "2**22"
	time ./$^ -l 4194304
	@echo "2**24"
	time ./$^ -l 16777216
	@echo "2**26"
	time ./$^ -l 268435456
	@echo "2**28"
	time ./$^ -l 536870912
	@echo "2**30"
	time ./$^ -l 1073741824

parallel_timings: parallel.out
	@echo "Running $^: 128"
	time ./$^ -l 128
	@echo "256"
	time ./$^ -l 256
	@echo "512"
	time ./$^ -l 512
	@echo "1024"
	time ./$^ -l 1024
	@echo "2048"
	time ./$^ -l 2048

