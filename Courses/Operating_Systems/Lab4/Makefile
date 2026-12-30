CC = gcc
CFLAGS = -g -Wall -Wshadow -Wunreachable-code -Wredundant-decls -Wmissing-declarations -Wold-style-definition -Wmissing-prototypes -Wdeclaration-after-statement -Wno-return-local-addr -Wuninitialized -Wextra -Wunused -Werror
all: psush
clean:
	rm -f psush psush.o cmd_parse.o *.o *~
psush.o: psush.c psush.h cmd_parse.h
	$(CC) $(CFLAGS) -c psush.c -o psush.o
cmd_parse.o: cmd_parse.c cmd_parse.h
	$(CC) $(CFLAGS) -c cmd_parse.c -o cmd_parse.o
psush: psush.o cmd_parse.o
	$(CC) $(CFLAGS) psush.o cmd_parse.o -o psush

