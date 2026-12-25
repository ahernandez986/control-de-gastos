/**
 * Dates in the time of Mexico City, whatever the phone says. The city stopped changing its clock in
 * October 2022, before any date that this app stores, so the difference is fixed.
 */
const MEXICO_CITY_OFFSET_MS = -6 * 60 * 60 * 1000;

export const MEXICO_CITY = 'America/Mexico_City';

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

const MONTHS = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

function local(milliseconds: number) {
  const date = new Date(milliseconds + MEXICO_CITY_OFFSET_MS);
  return {
    /** Days since 1970, to compare dates. */
    day: Math.floor(date.getTime() / DAY),
    year: date.getUTCFullYear(),
    dayAndMonth: `${date.getUTCDate()} ${MONTHS[date.getUTCMonth()]}`,
    time: `${date.getUTCHours()}:${String(date.getUTCMinutes()).padStart(2, '0')}`,
  };
}

/** "4 ene 2027". */
export function fullDate(iso: string): string {
  const { dayAndMonth, year } = local(Date.parse(iso));
  return `${dayAndMonth} ${year}`;
}

/** "8 ene 2027", from a date without a time, such as 2027-01-08. */
export const calendarDate = (date: string): string => fullDate(`${date}T12:00:00-06:00`);

const WEEKDAYS = ['Domingo', 'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado'];

/** "Hoy", "Ayer", "Lunes 14 dic" or "Lunes 14 dic 2026", from dates without a time. */
export function dayHeading(date: string, today: string): string {
  if (date === today) {
    return 'Hoy';
  }
  if (date === addDays(today, -1)) {
    return 'Ayer';
  }
  const { day, dayAndMonth, year } = local(atNoon(date).getTime());
  // 1 January 1970 was a Thursday.
  const weekday = WEEKDAYS[(day + 4) % 7];
  return `${weekday} ${dayAndMonth}${date.slice(0, 4) === today.slice(0, 4) ? '' : ` ${year}`}`;
}

/** "11 dic 2026 a 8 ene 2027", or "11 nov a 10 dic 2026" in the same year. */
export function dateRange(first: string, last: string): string {
  const start = calendarDate(first);
  return `${first.slice(0, 4) === last.slice(0, 4) ? start.slice(0, -5) : start} a ${calendarDate(last)}`;
}

/** Another date without a time, some days later or earlier. */
export const addDays = (date: string, days: number): string =>
  new Date(Date.parse(date) + days * DAY).toISOString().slice(0, 10);

/** For the calendar of iOS, which only knows moments. At noon no difference of hours changes the day. */
export const atNoon = (date: string): Date => new Date(`${date}T12:00:00-06:00`);

/** The day of a moment in Mexico City, such as 2027-01-08. */
export const dayOf = (moment: Date): string =>
  new Date(moment.getTime() + MEXICO_CITY_OFFSET_MS).toISOString().slice(0, 10);

/** "24 dic a las 7:30". */
export function dateAndTime(iso: string): string {
  const { dayAndMonth, time } = local(Date.parse(iso));
  return `${dayAndMonth} a las ${time}`;
}

/** "Hoy 7:30", "Ayer 7:30", "12 dic" or "12 dic 2026". */
export function recentDate(iso: string, now = Date.now()): string {
  const date = local(Date.parse(iso));
  const today = local(now);
  if (date.day === today.day) {
    return `Hoy ${date.time}`;
  }
  if (date.day === today.day - 1) {
    return `Ayer ${date.time}`;
  }
  return date.year === today.year ? date.dayAndMonth : `${date.dayAndMonth} ${date.year}`;
}

/** "hace 3 días". A phone with a slow clock does not show the future. */
export function timeAgo(iso: string, now = Date.now()): string {
  const elapsed = now - Date.parse(iso);
  if (elapsed < MINUTE) {
    return 'hace un momento';
  }
  if (elapsed < HOUR) {
    return `hace ${Math.floor(elapsed / MINUTE)} min`;
  }
  if (elapsed < DAY) {
    return `hace ${Math.floor(elapsed / HOUR)} h`;
  }
  const days = Math.floor(elapsed / DAY);
  return days === 1 ? 'hace 1 día' : `hace ${days} días`;
}
