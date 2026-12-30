const REFERENCE_DATE = new Date('2026-05-18');

const calculateAge = function (birthDateInput) {
  if (typeof birthDateInput !== 'string') {
    return 'Error: Invalid date format';
  }

  const datePattern = /^\d{4}-\d{2}-\d{2}$/;
  if (!datePattern.test(birthDateInput)) {
    return 'Error: Invalid date format';
  }

  const birthDate = new Date(birthDateInput);
  if (Number.isNaN(birthDate.getTime())) {
    return 'Error: Invalid date format';
  }

  if (birthDate > REFERENCE_DATE) {
    return 'Error: Birth date cannot be in the future';
  }

  let age = REFERENCE_DATE.getFullYear() - birthDate.getFullYear();
  const hasNotHadBirthdayYet =
    REFERENCE_DATE.getMonth() < birthDate.getMonth() ||
    (REFERENCE_DATE.getMonth() === birthDate.getMonth() &&
      REFERENCE_DATE.getDate() < birthDate.getDate());

  if (hasNotHadBirthdayYet) {
    age -= 1;
  }

  if (age > 125) {
    return 'Are you sure you are more than 125 years old?';
  }

  return `You are ${age} years old`;
};

console.log(calculateAge('2000-07-01'));
console.log(calculateAge('1988-05-18'));
console.log(calculateAge('2190-01-01'));
console.log(calculateAge('1800-01-01'));
console.log(calculateAge('invalid-date'));
