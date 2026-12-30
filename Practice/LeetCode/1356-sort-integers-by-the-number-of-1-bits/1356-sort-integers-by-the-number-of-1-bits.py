class Solution:
    def sortByBits(self, arr: List[int]) -> List[int]:
        def countBin(n):
            count = 0
            while n > 0:
                #print(n,count)
                if n%2 == 1:
                    count += 1
                n = n//2
            return count
        fin = [countBin(num) for num in arr]
        print(fin,countBin(3))
        return sorted(arr,key = lambda a : (countBin(a),a))