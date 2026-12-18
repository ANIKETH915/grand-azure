export const reception = ['ADMIN', 'STAFF'],
  inventory = reception;
export const allowed = (roles, account) => roles.includes(account?.role);
export const types = ['STANDARD', 'DELUXE', 'SUITE', 'LUXURY_SUITE', 'PRESIDENTIAL_SUITE'];
export const roomStates = ['AVAILABLE', 'OCCUPIED', 'CLEANING', 'MAINTENANCE'];
