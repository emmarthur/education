class Solution:
    def isToeplitzMatrix(self, matrix: List[List[int]]) -> bool:
        simi1 = True
        for i in range(len(matrix)):
            same = []
            j = 0
            k = i
            while True:
                if k == len(matrix) or j == len(matrix[0]):
                    break
                else:
                    same.append(matrix[k][j])
                    k += 1
                    j += 1
            simi1 = simi1 and (same == [same[0]]*len(same))
        simi2 = True
        for j in range(len(matrix[0])):
            i = 0
            same = []
            k = j
            while True:
                if i == len(matrix) or k == len(matrix[0]):
                    break
                else:
                    same.append(matrix[i][k])
                    k += 1
                    i += 1
            simi2 = simi2 and (same == [same[0]]*len(same))
        return (simi1 and simi2)
            
            
            
                