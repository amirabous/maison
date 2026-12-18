// The choices in the filter bar of the Designers mockup (Tunisian cities, rates in TND).
export const CITIES = ['Tunis', 'Sousse', 'Sfax', 'Hammamet', 'Nabeul', 'Bizerte'];
export const DESIGN_STYLES = ['Classic', 'Art Deco', 'Modern', 'Scandinavian', 'Mediterranean'];
/** Up to … TND per hour (the API wants cents). */
export const RATES = [120, 150, 180];

/** "Selma Gharbi" → first "Selma", last "Gharbi" (the last name is shown in italics). */
export function splitName(name: string): { first: string; last: string } {
  const [first, ...rest] = name.split(' ');
  return { first, last: rest.join(' ') };
}
