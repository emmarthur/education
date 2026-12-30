class Solution:
    def merge(self, intervals: List[List[int]]) -> List[List[int]]:
        start_list = sorted([c[0] for c in intervals])
        end_list = sorted([c[1] for c in intervals])
        new = []
        #print(new)
        for i in range(len(intervals)):
            new.append([start_list[i],end_list[i]])
        fin = [new[0]]
        for j in range(1,len(new)):
            if new[j][0] <= fin[-1][1]:
                fin[-1] = [fin[-1][0],new[j][1]]
            else:
                fin.append(new[j])
        return fin
        #fin = []
        #i = 1
        #while i < len(intervals):
        #    if start[i] <= end[i-1]:
        #if len(intervals) == 1:
        #    return [intervals[0]]
        #fin = [intervals[0]]
        #for i in range(1,len(intervals)):
        #    if fin[-]
        #return fin