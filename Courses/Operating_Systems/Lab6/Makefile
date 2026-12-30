CC = gcc
DEBUG = -g3 -O0
CFLAGS = $(DEBUG) -Wall -Wextra -Wshadow -Wunreachable-code -Wredundant-decls \
        -Wmissing-declarations -Wold-style-definition -Wmissing-prototypes \
        -Wdeclaration-after-statement -Wno-return-local-addr \
        -Wunsafe-loop-optimizations -Wuninitialized -Werror
LOCAL_INCLUDES = -I ~rchaney/argon2/include
LOCAL_LIBS = -L ~rchaney/argon2/lib/x86_64-linux-gnu -largon2

CFLAGS += $(LOCAL_INCLUDES)
LDFLAGS = $(DEBUG)
PROG1 = vargon
PROGS = $(PROG1)

all: $(PROGS)

$(PROG1): $(PROG1).o
	$(CC) -o $@ $^ $(LDFLAGS) $(LOCAL_LIBS)
	chmod a+rx,g-w $@

$(PROG1).o: vargon-threads.c vargon.h
	$(CC) $(CFLAGS) -c vargon-threads.c -o vargon.o

clean:
	rm -f $(PROGS) *.o *~ \#*

ci:
	if [ ! -d RCS ] ; then mkdir RCS; fi
	ci -t-none -m"vargon" -l *.[ch] ?akefile

co:
	co -f -l RCS/*.[ch] RCS/?akefile*
