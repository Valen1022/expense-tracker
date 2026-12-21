/** Shapes of the REST API (see the dossier). Money fields arrive as JSON numbers. */

export interface FieldError {
  field: string
  message: string
}

export interface ApiErrorBody {
  timestamp: string
  status: number
  error: string
  message: string
  path: string
  fieldErrors: FieldError[]
}
