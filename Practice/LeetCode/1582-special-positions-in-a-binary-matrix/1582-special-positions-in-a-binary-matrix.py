class Solution:
    def numSpecial(self, mat: List[List[int]]) -> int:
        fin_row = []
        fin2_row = []
        for i in range(len(mat)):
            one_list = []
            for j in range(len(mat[0])):
                if mat[i][j] == 1:
                    one_list.append((i,j))
            if len(one_list) == 1:
                fin_row += one_list
        for elem in fin_row:
            one_list = []
            for i in range(len(mat)):
                if mat[i][elem[1]] == 1:
                    one_list.append((i,elem[1]))
            if len(one_list) == 1:
                fin2_row += one_list
        return len(fin2_row)
                    
            