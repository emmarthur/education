class Solution:
    def allCellsDistOrder(self, rows: int, cols: int, rCenter: int, cCenter: int) -> List[List[int]]:
        fin = []
        for i in range(rows):
            for j in range(cols):
                fin.append([i,j])
        return sorted(fin,key = lambda x: abs(x[0]-rCenter)+abs(x[1]-cCenter))
    
                