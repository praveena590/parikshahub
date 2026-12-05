/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_APPLICATION_SERVICE_URL: string
  readonly VITE_ALLOCATION_SERVICE_URL: string
  readonly VITE_SCORING_SERVICE_URL: string
  readonly VITE_NOTIFY_SERVICE_URL: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
