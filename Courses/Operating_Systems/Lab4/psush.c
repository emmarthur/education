#include "psush.h"

// Global variables (accessible from cmd_parse.c)
pid_t current_child_pid = 0;  // PID of currently running child, 0 if none
char *history[MAX_HISTORY];
int history_count = 0;

void sigint_handler(int sig)
{
    (void)sig;  // Suppress unused parameter warning
    if (current_child_pid != 0) {
        kill(current_child_pid, SIGINT);
    }
}

char *get_current_dir(void)
{
    char *cwd = NULL;
    cwd = getcwd(NULL, 0);
    return cwd;
}

char *get_username(void)
{
    return getenv("USER");
}

char *get_hostname(void)
{
    char *hostname = NULL;
    size_t size = 256;
    
    hostname = malloc(size);
    if (hostname == NULL) {
        return NULL;
    }
    
    if (gethostname(hostname, size) != 0) {
        free(hostname);
        return NULL;
    }
    
    return hostname;
}

void display_prompt(void)
{
    char *cwd = NULL;
    char *username = NULL;
    char *hostname = NULL;
    
    if (!isatty(STDOUT_FILENO)) {
        return;
    }
    
    cwd = get_current_dir();
    username = get_username();
    hostname = get_hostname();
    
    if (cwd == NULL) {
        cwd = "?";
    }
    if (username == NULL) {
        username = "?";
    }
    if (hostname == NULL) {
        hostname = "?";
    }
    
    printf("PSUsh %s\n%s@%s # ", cwd, username, hostname);
    fflush(stdout);
    
    if (cwd != NULL && strcmp(cwd, "?") != 0) {
        free(cwd);
    }
    if (hostname != NULL && strcmp(hostname, "?") != 0) {
        free(hostname);
    }
}

// int is_bye_command(const char *line)
// {
//     if (line == NULL) {
//         return 0;
//     }
//     
//     // Skip leading whitespace
//     while (*line == ' ' || *line == '\t') {
//         line++;
//     }
//     
//     // Check if it's "bye"
//     if (strcmp(line, "bye") == 0) {
//         return 1;
//     }
//     
//     return 0;
// }

void add_to_history(const char *line)
{
    char *cmd_copy = NULL;
    
    if (line == NULL) {
        return;
    }
    
    // Allocate memory for the command string
    cmd_copy = malloc(strlen(line) + 1);
    if (cmd_copy == NULL) {
        return;  // Out of memory
    }
    
    strcpy(cmd_copy, line);
    
    // If we have less than 15 commands, just add to the end
    if (history_count < MAX_HISTORY) {
        history[history_count] = cmd_copy;
        history_count++;
    } else {
        // Free the oldest command
        free(history[0]);
        
        // Shift all commands down by one position
        memmove(&history[0], &history[1], (MAX_HISTORY - 1) * sizeof(char *));
        
        // Add new command at the end
        history[MAX_HISTORY - 1] = cmd_copy;
    }
}

void cleanup_history(void)
{
    int i;
    
    for (i = 0; i < history_count; i++) {
        if (history[i] != NULL) {
            free(history[i]);
            history[i] = NULL;
        }
    }
    history_count = 0;
}

int main(void)
{
    char line[MAX_STR_LEN];
    char *ret_val;
    char *raw_cmd;
    char *line_copy;
    cmd_list_t *cmd_list;
    cmd_t *cmd;
    int cmd_count;

    // Register signal handler for Control-C
    signal(SIGINT, sigint_handler);
    
    while (1) {
        display_prompt();
        
        memset(line, 0, MAX_STR_LEN);
        ret_val = fgets(line, MAX_STR_LEN, stdin);
        
        if (ret_val == NULL) {
            // Control-D pressed
            printf("\n");
            break;
        }
        
        // Remove newline if present
        if (strlen(line) > 0 && line[strlen(line) - 1] == '\n') {
            line[strlen(line) - 1] = '\0';
        }
        
        // Check for empty line
        if (strlen(line) == 0) {
            continue;
        }
        
        // Check for bye command
        if (strcmp(line, BYE_CMD) == 0) {
            break;
        }
        
        // Make a copy of line for history to avoid modifying the original string
        line_copy = malloc(strlen(line) + 1);
        if (line_copy == NULL) {
            continue;
        }
        strcpy(line_copy, line);
        
        // Split by pipes and create command list
        raw_cmd = strtok(line, PIPE_DELIM);
        cmd_list = (cmd_list_t *) calloc(1, sizeof(cmd_list_t));
        if (cmd_list == NULL) {
            continue;
        }
        
        cmd_count = 0;
        while (raw_cmd != NULL) {
            cmd = (cmd_t *) calloc(1, sizeof(cmd_t));
            if (cmd == NULL) {
                free_list(cmd_list);
                break;
            }
            
            cmd->raw_cmd = strdup(raw_cmd);
            cmd->list_location = cmd_count++;
            
            if (cmd_list->head == NULL) {
                cmd_list->tail = cmd_list->head = cmd;
            } else {
                cmd_list->tail->next = cmd;
                cmd_list->tail = cmd;
            }
            cmd_list->count++;            
            raw_cmd = strtok(NULL, PIPE_DELIM);
        }
        
        if (cmd_list->count == 0) {
            free(cmd_list);
            continue;
        }
        
        // Parse commands
        parse_commands(cmd_list);
        
        // Check for bye command before execution
        if (cmd_list->count == 1 && cmd_list->head != NULL) {
            if (strcmp(cmd_list->head->cmd, BYE_CMD) == 0) {
                free_list(cmd_list);
                break;
            }
        }
        
        // Execute commands using exec_commands from cmd_parse.c
        exec_commands(cmd_list);
        
        // Add to history (except for history command itself)
        if (cmd_list->count == 1 && cmd_list->head != NULL) {
            if (strcmp(cmd_list->head->cmd, HISTORY_CMD) != 0) {
                add_to_history(line_copy);
            }
        } else {
            // Pipeline - add to history
            add_to_history(line_copy);
        }
        
        // Free command list and line copy
        free_list(cmd_list);
        free(line_copy);
    }
    
    // Clean up history before exiting
    cleanup_history();
    
    return 0;
}

