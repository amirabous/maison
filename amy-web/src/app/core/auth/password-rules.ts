import { AbstractControl, ValidationErrors } from '@angular/forms';

// The password rules shown under the field in the mockups: "10+ characters · One number · One capital letter".
export const PASSWORD_RULES = [
  { label: '10+ characters', test: (v: string) => v.length >= 10 },
  { label: 'One number', test: (v: string) => /\d/.test(v) },
  { label: 'One capital letter', test: (v: string) => /[A-Z]/.test(v) },
];

export function strongPassword(control: AbstractControl): ValidationErrors | null {
  const value = String(control.value ?? '');
  return PASSWORD_RULES.every((rule) => rule.test(value)) ? null : { weakPassword: true };
}

/** For a form group with "password" and "confirm" fields. */
export function samePasswords(group: AbstractControl): ValidationErrors | null {
  return group.get('password')?.value === group.get('confirm')?.value ? null : { mismatch: true };
}
