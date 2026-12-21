/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Optional absolute API origin. Leave empty to call the same origin. */
  readonly VITE_API_BASE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
