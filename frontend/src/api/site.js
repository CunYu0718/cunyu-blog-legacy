import { request } from './http'

let capabilitiesRequest

export function getSiteCapabilities() {
  if (!capabilitiesRequest) {
    capabilitiesRequest = request('/api/site/capabilities')
      .catch((error) => {
        capabilitiesRequest = null
        throw error
      })
  }
  return capabilitiesRequest
}
