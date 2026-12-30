import { createRemoteJWKSet, jwtVerify } from 'jose'

export type AppConfig = { PROJECT_NUMBER: string; APP_ID: string; PREVIEW_APP_ID?: string }
export const appKeys = createRemoteJWKSet(new URL('https://firebaseappcheck.googleapis.com/v1/jwks'))

export async function verifyApp(token: string, env: AppConfig, key: Parameters<typeof jwtVerify>[1] = appKeys) {
  const { payload } = await jwtVerify(token, key, {
    algorithms: ['RS256'], requiredClaims: ['sub', 'exp', 'iat'], typ: 'JWT',
    issuer: 'https://firebaseappcheck.googleapis.com/' + env.PROJECT_NUMBER,
    audience: 'projects/' + env.PROJECT_NUMBER,
  })
  if (!payload.sub || (payload.sub !== env.APP_ID && payload.sub !== env.PREVIEW_APP_ID) ||
      payload.iat! > Date.now() / 1000) throw new Error('Invalid app')
  return payload.exp!
}
