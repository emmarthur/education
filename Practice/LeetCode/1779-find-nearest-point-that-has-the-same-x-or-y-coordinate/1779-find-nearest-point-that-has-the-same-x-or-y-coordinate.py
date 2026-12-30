class Solution:
    def nearestValidPoint(self, x: int, y: int, points: List[List[int]]) -> int:
        validic = {}
        for i in range(len(points)):
            if points[i][0] == x:
                absy = abs(y - points[i][1])
                if absy not in validic:
                    validic[absy] = [i]
                else:
                    validic[absy].append(i)
            elif points[i][1] == y:
                absy = abs(x - points[i][0])
                if absy not in validic:
                    validic[absy] = [i]
                else:
                    validic[absy].append(i)
        if validic == {}:
            return -1
        else:
            miny = min(validic.keys())
            return min(validic[miny])
            
                    