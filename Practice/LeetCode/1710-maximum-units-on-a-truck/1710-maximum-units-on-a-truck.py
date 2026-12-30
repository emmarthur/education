class Solution:
    def maximumUnits(self, boxTypes: List[List[int]], truckSize: int) -> int:
        box_sort = sorted(boxTypes,key= lambda a: a[1])
        print(box_sort)
        ind = 0
        total = 0
        i = len(boxTypes)-1
        while ind <= truckSize and i >= 0:
            total += box_sort[i][0]*box_sort[i][1]
            ind += box_sort[i][0]
            i-=1
        #print(ind,total)
        if ind > truckSize:
            i += 1
            while ind > truckSize:
                total -= box_sort[i][1]
                ind -= 1
            return total
        return total
            
        
                
                        
                