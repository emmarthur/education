class Solution:
    def luckyNumbers (self, matrix: List[List[int]]) -> List[int]:
        row_mins = {}
        fin = []
        for i in range(len(matrix)):
            row_mins[min(matrix[i])] = -1
        for j in range(len(matrix[0])):
            col = []
            for k in range(len(matrix)):
                col.append(matrix[k][j])
            maxy = max(col)
            if maxy in row_mins:
                fin.append(maxy)
        return fin