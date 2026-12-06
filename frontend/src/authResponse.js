const INVALID_AUTH_RESPONSE = 'Risposta di accesso non valida. Riprova e, se il problema persiste, contatta l’assistenza.'

export function parseAuthResponse(payload) {
  if (
    payload === null ||
    typeof payload !== 'object' ||
    Array.isArray(payload) ||
    typeof payload.token !== 'string' ||
    !payload.token.trim() ||
    payload.user === null ||
    typeof payload.user !== 'object' ||
    Array.isArray(payload.user) ||
    !['ADMIN', 'CLIENT'].includes(payload.user.role)
  ) {
    throw new Error(INVALID_AUTH_RESPONSE)
  }

  return { token: payload.token, user: payload.user }
}
