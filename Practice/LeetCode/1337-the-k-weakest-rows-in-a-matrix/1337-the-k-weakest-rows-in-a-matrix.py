class Solution:
    def kWeakestRows(self, mat: List[List[int]], k: int) -> List[int]:
        col = len(mat[0])+0
        for i in range(len(mat)):
            total = 0
            temp = mat[i]+[]
            for j in range(col):
                #print(i,j,total)
                if mat[i][j] == 1: 
                    total += 1
            mat[i] = (mat[i],i,total)
        fin = sorted(mat,key = lambda a : (a[2],a[1]))
        #print(fin)
        res = [fin[i][1]for i in range(k)]
        return res 
        