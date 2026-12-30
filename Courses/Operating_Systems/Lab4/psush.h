#ifndef _PSUSH_H
#define _PSUSH_H

#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <signal.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <fcntl.h>
#include "cmd_parse.h"

// Constants
#define MAX_HISTORY 15

// Global variables (used by cmd_parse.c)
extern char *history[MAX_HISTORY];
extern int history_count;
extern pid_t current_child_pid;

// Function prototypes
char *get_current_dir(void);
char *get_username(void);
char *get_hostname(void);
void display_prompt(void);
// int is_bye_command(const char *line);
void add_to_history(const char *line);
void cleanup_history(void);
void sigint_handler(int sig);

#endif // _PSUSH_H

