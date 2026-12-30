class Solution:
    def maxScore(self, cardPoints: List[int], k: int) -> int:
        top = [0]
        bottom = [0]
        #top[0] = 0
        #bottom[-1] = 0
        total = 0
        for i in range(k):
            total += cardPoints[i]
            top += [total]
        total = 0
        for j in range(-1,-k-1,-1):
            total += cardPoints[j]
            bottom = [total]+bottom 
            #print(j,bottom)
        maxy = 0 
        #print(bottom,top)
        for k in range(k+1):
            if top[k]+bottom[k] > maxy:
                maxy = top[k]+bottom[k]
        return maxy