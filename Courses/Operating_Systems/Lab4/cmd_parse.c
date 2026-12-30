// R Jesse Chaney
// rchaney@pdx.edu

#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <stdlib.h>
#include <sys/param.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <signal.h>
#include <fcntl.h>

#include "cmd_parse.h"

// External declarations for history and signal handling from psush.c
#define MAX_HISTORY 15
extern char *history[MAX_HISTORY];
extern int history_count;
extern pid_t current_child_pid;

// Helper function declarations
static int build_argv_from_cmd(cmd_t *cmd, char *argv[], int max_args);
static int execute_history_display(void);

#define PROMPT_LEN 128

// I have this a global so that I don't have to pass it to every
// function where I might want to use it. Yes, I know global variables
// are frowned upon, but there are a couple useful uses for them.
// This is one.
unsigned short is_verbose = 0;

// Helper function to convert param_list to argv array
static int
build_argv_from_cmd(cmd_t *cmd, char *argv[], int max_args)
{
    param_t *param;
    int argc = 0;
    
    if (cmd == NULL || cmd->cmd == NULL) {
        return 0;
    }
    
    // First argument is the command name
    argv[argc++] = cmd->cmd;
    
    // Add parameters from param_list
    param = cmd->param_list;
    while (param != NULL && argc < max_args - 1) {
        argv[argc++] = param->param;
        param = param->next;
    }
    
    argv[argc] = NULL;
    return argc;
}

// Helper function to display history
static int
execute_history_display(void)
{
    int i;
    
    // Display all history entries numbered
    for (i = 0; i < history_count; i++) {
        printf("%d: %s\n", i + 1, history[i]);
    }
    return 1;
}

int 
process_user_input_simple(void)
{
    char str[MAX_STR_LEN] = {'\0'};
    char *ret_val = NULL;
    char *raw_cmd = NULL;
    cmd_list_t *cmd_list = NULL;
    int cmd_count = 0;
    char prompt[PROMPT_LEN] = {'\0'};

    for ( ; ; ) {
        // Set up a cool user prompt.
        // test to see of stdout is a terminal device (a tty)
        sprintf(prompt, " %s <put directory here> \n%s<put @system name here> # "
                , PROMPT_STR
                //, current working directory
                , getenv("LOGNAME")
                //, fully qualified hostname
            );
        fputs(prompt, stdout);
        memset(str, 0, MAX_STR_LEN);
        ret_val = fgets(str, MAX_STR_LEN, stdin);

        if (NULL == ret_val) {
            // end of input, a control-D was pressed.
            // Bust out of the input loop and go home.
            break;
        }

        // STOMP on the pesky trailing newline returned from fgets().
        if (str[strlen(str) - 1] == '\n') {
            // replace the newline with a NULL
            str[strlen(str) - 1] = '\0';
        }
        if (strlen(str) == 0) {
            // An empty command line.
            // Just jump back to the promt and fgets().
            // Don't start telling me I'm going to get cooties by
            // using continue.
            continue;
        }

        if (strcmp(str, BYE_CMD) == 0) {
            // Pickup your toys and go home. I just hope there are not
            // any memory leaks. ;-)
            break;
        }

        // I put the update of the history of command in here.

        // Basic commands are pipe delimited.
        // This is really for Stage 2.
        raw_cmd = strtok(str, PIPE_DELIM);

        cmd_list = (cmd_list_t *) calloc(1, sizeof(cmd_list_t));

        // This block should probably be put into its own function.
        cmd_count = 0;
        while (raw_cmd != NULL ) {
            cmd_t *cmd = (cmd_t *) calloc(1, sizeof(cmd_t));

            cmd->raw_cmd = strdup(raw_cmd);
            cmd->list_location = cmd_count++;

            if (cmd_list->head == NULL) {
                // An empty list.
                cmd_list->tail = cmd_list->head = cmd;
            }
            else {
                // Make this the last in the list of cmds
                cmd_list->tail->next = cmd;
                cmd_list->tail = cmd;
            }
            cmd_list->count++;

            // Get the next raw command.
            raw_cmd = strtok(NULL, PIPE_DELIM);
        }
        // Now that I have a linked list of the pipe delimited commands,
        // go through each individual command.
        parse_commands(cmd_list);

        // This is a really good place to call a function to exec the
        // the commands just parsed from the user's command line.
        exec_commands(cmd_list);

        // We (that includes you) need to free up all the stuff we just
        // allocated from the heap. That linked list of linked lists looks
        // like it will be nasty to free up, but just follow the memory.
        free_list(cmd_list);
        cmd_list = NULL;
    }

    return(EXIT_SUCCESS);
}

void 
simple_argv(int argc, char *argv[] )
{
    int opt;

    while ((opt = getopt(argc, argv, "hv")) != -1) {
        switch (opt) {
        case 'h':
            // help
            // Show something helpful
            fprintf(stdout, "You must be out of your Vulcan mind if you think\n"
                    "I'm going to put helpful things in here.\n\n");
            exit(EXIT_SUCCESS);
            break;
        case 'v':
            // verbose option to anything
            // I have this such that I can have -v on the command line multiple
            // time to increase the verbosity of the output.
            is_verbose++;
            if (is_verbose) {
                fprintf(stderr, "verbose: verbose option selected: %d\n"
                        , is_verbose);
            }
            break;
        case '?':
            fprintf(stderr, "*** Unknown option used, ignoring. ***\n");
            break;
        default:
            fprintf(stderr, "*** Oops, something strange happened <%c> ... ignoring ...***\n", opt);
            break;
        }
    }
}

void 
exec_commands( cmd_list_t *cmds ) 
{
    cmd_t *cmd = cmds->head;

    if (1 == cmds->count) {
        if (!cmd->cmd) {
            // if it is an empty command, bail.
            return;
        }
        if (0 == strcmp(cmd->cmd, CD_CMD)) {
            const char *dir = NULL;
            char *home = NULL;
            
                if (0 == cmd->param_count) {
                // Just a "cd" on the command line without a target directory
                // need to cd to the HOME directory.
                home = getenv("HOME");
                if (home == NULL) {
                    return;  // HOME not set
                }
                dir = home;
            }
            else {
                // try and cd to the target directory. It would be good to check
                // for errors here.
                dir = cmd->param_list->param;
            }
            
            if (chdir(dir) != 0) {
                // Error changing directory
                return;
            }
        }
        else if (0 == strcmp(cmd->cmd, CWD_CMD)) {
            char str[MAXPATHLEN];

            // Fetch the Current Working Wirectory (CWD).
            // aka - get country western dancing
            getcwd(str, MAXPATHLEN); 
            printf(" " CWD_CMD ": %s\n", str);
        }
        else if (0 == strcmp(cmd->cmd, ECHO_CMD)) {
            param_t *param = cmd->param_list;
            int first = 1;
            
            while (param != NULL) {
                if (!first) {
                    printf(" ");
                }
                printf("%s", param->param);
                first = 0;
                param = param->next;
            }
            printf("\n");
        }
        else if (0 == strcmp(cmd->cmd, HISTORY_CMD)) {
            execute_history_display();
        }
        else {
            // A single command to create and exec
            char *argv[64];
            int argc;
            pid_t pid;
            int status;
            int fd;
            
            argc = build_argv_from_cmd(cmd, argv, 64);
            if (argc == 0) {
                return;
            }
            
            pid = fork();
            if (pid < 0) {
                return;
            } else if (pid == 0) {
                // Child process - handle redirection
                if (cmd->input_src == REDIRECT_FILE && cmd->input_file_name != NULL) {
                    fd = open(cmd->input_file_name, O_RDONLY);
                    if (fd >= 0) {
                        dup2(fd, STDIN_FILENO);
                        close(fd);
                    }
                }
                
                if (cmd->output_dest == REDIRECT_FILE && cmd->output_file_name != NULL) {
                    fd = open(cmd->output_file_name, O_CREAT | O_WRONLY | O_TRUNC, 0644);
                    if (fd >= 0) {
                        dup2(fd, STDOUT_FILENO);
                        close(fd);
                    }
                }
                
                execvp(argv[0], argv);
                exit(1);
            } else {
                // Parent process
                current_child_pid = pid;
                wait(&status);
                current_child_pid = 0;
                
                if (WIFSIGNALED(status) && WTERMSIG(status) == SIGINT) {
                    printf("child process killed %d\n", pid);
                    fflush(stdout);
                }
            }
        }
    }
    else {
        // More than one command on the command line - pipeline execution
        cmd_t *pcmd;
        int pipe_fds[31][2];
        pid_t pids[32];
        int status;
        int i;
        int j;
        int fd;
        
        // Create pipes
        for (i = 0; i < cmds->count - 1; i++) {
            if (pipe(pipe_fds[i]) == -1) {
                return;
            }
        }
        
        // Fork processes for each command
        pcmd = cmds->head;
        j = 0;
        while (pcmd != NULL && j < cmds->count) {
            pids[j] = fork();
            
            if (pids[j] == -1) {
                return;
            }
            
            if (pids[j] == 0) {
                // Child process
                // Set up input redirection first
                if (j > 0) {
                    dup2(pipe_fds[j - 1][0], STDIN_FILENO);
                }
                // Set up output redirection
                if (j < cmds->count - 1) {
                    dup2(pipe_fds[j][1], STDOUT_FILENO);
                }
                
                // Handle file redirection (overrides pipe redirection)
                if (pcmd->input_src == REDIRECT_FILE && pcmd->input_file_name != NULL) {
                    fd = open(pcmd->input_file_name, O_RDONLY);
                    if (fd >= 0) {
                        dup2(fd, STDIN_FILENO);
                        close(fd);
                    }
                }
                if (pcmd->output_dest == REDIRECT_FILE && pcmd->output_file_name != NULL) {
                    fd = open(pcmd->output_file_name, O_CREAT | O_WRONLY | O_TRUNC, 0644);
                    if (fd >= 0) {
                        dup2(fd, STDOUT_FILENO);
                        close(fd);
                    }
                }
                
                // Close all pipes after redirection is set up
                for (i = 0; i < cmds->count - 1; i++) {
                    close(pipe_fds[i][0]);
                    close(pipe_fds[i][1]);
                }
                
                // Execute the command
                if (strcmp(pcmd->cmd, CD_CMD) == 0 || 
                    strcmp(pcmd->cmd, CWD_CMD) == 0 ||
                    strcmp(pcmd->cmd, ECHO_CMD) == 0 ||
                    strcmp(pcmd->cmd, HISTORY_CMD) == 0) {
                    // Built-in in pipeline - shouldn't happen, but handle gracefully
                    exit(1);
                } else {
                    char *argv[64];
                    int argc = build_argv_from_cmd(pcmd, argv, 64);
                    if (argc > 0) {
                        execvp(argv[0], argv);
                    }
                    exit(1);
                }
            }
            
            pcmd = pcmd->next;
            j++;
        }
        
        // Close all pipes in parent
        for (i = 0; i < cmds->count - 1; i++) {
            close(pipe_fds[i][0]);
            close(pipe_fds[i][1]);
        }
        
        // Wait for all children
        for (j = 0; j < cmds->count; j++) {
            current_child_pid = pids[j];
            wait(&status);
            current_child_pid = 0;
            
            if (WIFSIGNALED(status) && WTERMSIG(status) == SIGINT) {
                printf("child process killed %d\n", pids[j]);
                fflush(stdout);
            }
        }
    }
}

void
free_list(cmd_list_t *cmd_list)
{
    cmd_t *cmd;
    cmd_t *next_cmd;
    
    if (cmd_list == NULL) {
        return;
    }
    
    cmd = cmd_list->head;
    while (cmd != NULL) {
        next_cmd = cmd->next;
        free_cmd(cmd);
        cmd = next_cmd;
    }
    
    free(cmd_list);
}

void
print_list(cmd_list_t *cmd_list)
{
    cmd_t *cmd = cmd_list->head;

    while (NULL != cmd) {
        print_cmd(cmd);
        cmd = cmd->next;
    }
}

void
free_cmd (cmd_t *cmd)
{
    param_t *param;
    param_t *next_param;
    
    if (cmd == NULL) {
        return;
    }
    
    // Free the raw command string
    if (cmd->raw_cmd != NULL) {
        free(cmd->raw_cmd);
    }
    
    // Free the command name
    if (cmd->cmd != NULL) {
        free(cmd->cmd);
    }
    
    // Free input/output file names
    if (cmd->input_file_name != NULL) {
        free(cmd->input_file_name);
    }
    if (cmd->output_file_name != NULL) {
        free(cmd->output_file_name);
    }
    
    // Free parameter list
    param = cmd->param_list;
    while (param != NULL) {
        next_param = param->next;
        if (param->param != NULL) {
            free(param->param);
        }
        free(param);
        param = next_param;
    }
    
    free(cmd);
}

// Oooooo, this is nice. Show the fully parsed command line in a nice
// easy to read and digest format.
void
print_cmd(cmd_t *cmd)
{
    param_t *param = NULL;
    int pcount = 1;

    fprintf(stderr,"raw text: +%s+\n", cmd->raw_cmd);
    fprintf(stderr,"\tbase command: +%s+\n", cmd->cmd);
    fprintf(stderr,"\tparam count: %d\n", cmd->param_count);
    param = cmd->param_list;

    while (NULL != param) {
        fprintf(stderr,"\t\tparam %d: %s\n", pcount, param->param);
        param = param->next;
        pcount++;
    }

    fprintf(stderr,"\tinput source: %s\n"
            , (cmd->input_src == REDIRECT_FILE ? "redirect file" :
               (cmd->input_src == REDIRECT_PIPE ? "redirect pipe" : "redirect none")));
    fprintf(stderr,"\toutput dest:  %s\n"
            , (cmd->output_dest == REDIRECT_FILE ? "redirect file" :
               (cmd->output_dest == REDIRECT_PIPE ? "redirect pipe" : "redirect none")));
    fprintf(stderr,"\tinput file name:  %s\n"
            , (NULL == cmd->input_file_name ? "<na>" : cmd->input_file_name));
    fprintf(stderr,"\toutput file name: %s\n"
            , (NULL == cmd->output_file_name ? "<na>" : cmd->output_file_name));
    fprintf(stderr,"\tlocation in list of commands: %d\n", cmd->list_location);
    fprintf(stderr,"\n");
}

// Remember how I told you that use of alloca() is
// dangerous? You can trust me. I'm a professional.
// And, if you mention this in class, I'll deny it
// ever happened. What happens in stralloca stays in
// stralloca.
#define stralloca(_R,_S) { (_R) = alloca(strlen(_S) + 1); strcpy(_R,_S); }

void
parse_commands(cmd_list_t *cmd_list)
{
    cmd_t *cmd = cmd_list->head;
    char *arg;
    char *raw;

    while (cmd) {
        // Because I'm going to be calling strtok() on the string, which does
        // alter the string, I want to make a copy of it. That's why I strdup()
        // it.
        // Given that command lines should not be tooooo long, this might
        // be a reasonable place to try out alloca(), to replace the strdup()
        // used below. It would reduce heap fragmentation.
        //raw = strdup(cmd->raw_cmd);

        // Following my comments and trying out alloca() in here. I feel the rush
        // of excitement from the pending doom of alloca(), from a macro even.
        // It's like double exciting.
        stralloca(raw, cmd->raw_cmd);

        arg = strtok(raw, SPACE_DELIM);
        if (NULL == arg) {
            // The way I've done this is like ya'know way UGLY.
            // Please, look away.
            // If the first command from the command line is empty,
            // ignore it and move to the next command.
            // No need free with alloca memory.
            //free(raw);
            cmd = cmd->next;
            // I guess I could put everything below in an else block.
            continue;
        }
        // I put something in here to strip out the single quotes if
        // they are the first/last characters in arg.
        if (arg[0] == '\'') {
            arg++;
        }
        if (arg[strlen(arg) - 1] == '\'') {
            arg[strlen(arg) - 1] = '\0';
        }
        cmd->cmd = strdup(arg);
        // Initialize these to the default values.
        cmd->input_src = REDIRECT_NONE;
        cmd->output_dest = REDIRECT_NONE;

        while ((arg = strtok(NULL, SPACE_DELIM)) != NULL) {
            if (strcmp(arg, REDIR_IN) == 0) {
                // redirect stdin

                //
                // If the input_src is something other than REDIRECT_NONE, then
                // this is an improper command.
                //

                // If this is anything other than the FIRST cmd in the list,
                // then this is an error.

                cmd->input_file_name = strdup(strtok(NULL, SPACE_DELIM));
                cmd->input_src = REDIRECT_FILE;
            }
            else if (strcmp(arg, REDIR_OUT) == 0) {
                // redirect stdout
                       
                //
                // If the output_dest is something other than REDIRECT_NONE, then
                // this is an improper command.
                //

                // If this is anything other than the LAST cmd in the list,
                // then this is an error.

                cmd->output_file_name = strdup(strtok(NULL, SPACE_DELIM));
                cmd->output_dest = REDIRECT_FILE;
            }
            else {
                // add next param
                param_t *param = (param_t *) calloc(1, sizeof(param_t));
                param_t *cparam = cmd->param_list;

                cmd->param_count++;
                // Put something in here to strip out the single quotes if
                // they are the first/last characters in arg.
                if (arg[0] == '\'') {
                    arg++;
                }
                if (arg[strlen(arg) - 1] == '\'') {
                    arg[strlen(arg) - 1] = '\0';
                }
                param->param = strdup(arg);
                if (NULL == cparam) {
                    cmd->param_list = param;
                }
                else {
                    // I should put a tail pointer on this.
                    while (cparam->next != NULL) {
                        cparam = cparam->next;
                    }
                    cparam->next = param;
                }
            }
        }
        // This could overwite some bogus file redirection.
        if (cmd->list_location > 0) {
            cmd->input_src = REDIRECT_PIPE;
        }
        if (cmd->list_location < (cmd_list->count - 1)) {
            cmd->output_dest = REDIRECT_PIPE;
        }

        // No need free with alloca memory.
        //free(raw);
        cmd = cmd->next;
    }

    if (is_verbose > 0) {
        print_list(cmd_list);
    }
}
