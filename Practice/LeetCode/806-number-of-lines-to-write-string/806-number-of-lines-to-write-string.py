class Solution:
    def numberOfLines(self, widths: List[int], s: str) -> List[int]:
        alpha = {'a':0,'b':1,'c':2,'d':3,'e':4,'f':5,'g':6,'h':7,'i':8,'j':9,
                 'k':10,'l':11,'m':12,'n':13,'o':14,'p':15,'q':16,'r':17,'s':18,
                't':19,'u':20,'v':21,'w':22,'x':23,'y':24,'z':25}
        widic = {i: widths[i]for i in range(len(widths))}
        total = 0
        lis = []
        for char in s:
            if total+widic[alpha[char]] <= 100:
                total+=widic[alpha[char]]
            else:
                lis.append(total)
                total = widic[alpha[char]]
        lis.append(total)
        return [len(lis),total]
        #print(total)
        #if total%100 == 0:
        #    return [total//100,100]
        #else:
        #    return [(total//100)+1,total%100]