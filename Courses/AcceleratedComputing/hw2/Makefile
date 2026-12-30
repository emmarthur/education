NVCC = nvcc
CFLAGS = -O2

all: life life_seq

life: life.cu
	$(NVCC) $(CFLAGS) -o life life.cu

life_seq: life_seq.c
	gcc $(CFLAGS) -o life_seq life_seq.c

clean:
	rm -f life life_seq