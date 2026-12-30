class Solution:
    def checkXMatrix(self, grid: List[List[int]]) -> bool:
        for i in range(len(grid)):
            for j in range(len(grid[0])):
                if abs(i-j) == 0 or i+j == len(grid)-1:
                    if grid[i][j] == 0:
                        return False
                else:
                     if grid[i][j] != 0:
                        return False
        return True