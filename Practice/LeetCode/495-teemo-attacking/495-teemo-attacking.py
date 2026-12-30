class Solution:
    def findPoisonedDuration(self, timeSeries: List[int], duration: int) -> int:
        total = 0
        timer = 0
        for i in range(len(timeSeries)-1):
            if timeSeries[i+1] <= timeSeries[i]+duration-1:
                total = total + (timeSeries[i+1]-timeSeries[i])
            else:
                total = total +duration
        total += duration
        return total