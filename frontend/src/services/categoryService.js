import { request } from './api.js'

export const getCategories = () => request('/categories')
