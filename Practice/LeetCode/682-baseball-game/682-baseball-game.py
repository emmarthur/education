class Solution:
    def calPoints(self, ops: List[str]) -> int:
        score = ops[0]
        record = []
        for i in range(len(ops)):
            #print(record)
            if ops[i] == "+":
                score = record[-1] + record[-2]
                record.append(score)
            elif ops[i] == "D":
                score = record[-1]*2
                record.append(score)
            elif ops[i] == "C":
                record = record[:len(record)-1]
            else:
                score = int(ops[i])
                record.append(score)
        return sum(record)