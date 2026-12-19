/** Every API call goes through the existing Spring Cloud Gateway. */
export const GATEWAY_URL = 'http://localhost:9999';

export const API = {
  credit: `${GATEWAY_URL}/CREDIT-SERVICE/api`,
  analytics: `${GATEWAY_URL}/ANALYTICS-SERVICE/api/analytics`,
  ebank: `${GATEWAY_URL}/EBANK-SERVICE`,
};

export const KEYCLOAK_CONFIG = {
  url: 'http://localhost:8080',
  realm: 'ebank-realm',
  clientId: 'ebank-angular',
};
