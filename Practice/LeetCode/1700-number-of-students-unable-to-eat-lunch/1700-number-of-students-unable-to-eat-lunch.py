class Solution:
    def countStudents(self, students: List[int], sandwiches: List[int]) -> int:
        #print(not(0))
        while students != [] and not ((students == [1]*len(students) and sandwiches[0] == 0) or  (students == [0]*len(students) and sandwiches[0] == 1)):
            if students[0] == sandwiches[0]:
                students = students[1:]
                sandwiches = sandwiches[1:]
            else:
                students = students[1:] + [students[0]]
        return len(students)