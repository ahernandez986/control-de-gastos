import type { Category } from '../api/generated';

export const CATEGORIES: Record<Category, string> = {
  GROCERIES: 'Supermercado',
  RESTAURANTS: 'Restaurantes',
  TRANSPORT: 'Transporte y gasolina',
  HEALTH: 'Salud',
  HOME: 'Hogar y servicios',
  ONLINE_SHOPPING: 'Compras en línea',
  CLOTHING: 'Ropa',
  ENTERTAINMENT: 'Entretenimiento',
  SUBSCRIPTIONS: 'Suscripciones',
  EDUCATION: 'Educación',
  TRAVEL: 'Viajes',
  OTHER: 'Otros',
};
