class Solution:
    def countNegatives(self, grid: List[List[int]]) -> int:
        l ,r, t, b = 0,len(grid[0])-1, 0, len(grid)-1
        total = 0
        print(total,l,r,t,b) 
        while t <= b and l <= r:
            if grid[t][r]< 0:
                total = total + (b-t) + 1
                r -= 1
                print(total,l,r,t,b) 
            else:
                t += 1
                print(total,l,r,t,b)
            if t > b or r < l: break 
            if grid[b][r] >= 0:
                b -= 1
                r -= 1
                print(total,l,r,t,b)
            if t > b or r < l: break
            if grid[b][l] < 0:
                total = total + (r-l) + 1
                b -= 1
                print(total,l,r,t,b) 
            else:
                l += 1
                print(total,l,r,t,b)
            if t > b or r < l: break
            if grid[t][l] < 0:
                total = total + (b-t) + 1 +(r-l)
                t += 1
                l += 1
                print(total,l,r,t,b)
            if t > b or r < l: break
        return total
                
            