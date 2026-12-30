class Solution:
    def shiftGrid(self, grid: List[List[int]], k: int) -> List[List[int]]:
        new_mat = [[0]*len(grid[0]) for i in range(len(grid))]
        for i in range(len(grid)):
            for j in range(len(grid[0])):
                fin_r = i
                fin_c = j
                for m in range(k):
                    if fin_r == len(grid)-1 and fin_c == len(grid[0])-1:
                        fin_r = 0
                        fin_c = 0
                    elif fin_c == len(grid[0])-1:
                        fin_r += 1
                        fin_c = 0
                    else:
                        fin_c += 1
                #if i == len(grid)-1 and j+k >= len(grid[0]):
                #    new_mat[0][(j+k)%len(grid[0])] = grid[i][j]   
                #elif j + k >= len(grid[0]):
                #    new_mat[i+1][(j+k)%len(grid[0])] = grid[i][j]
                #else:
                #    new_mat[i][j+k] = grid[i][j]
                new_mat[fin_r][fin_c] = grid[i][j]
        return new_mat