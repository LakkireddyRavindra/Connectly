import axios from 'axios'
export const api=axios.create({baseURL:'/api',timeout:15000})
export async function login(values){
const {data}=await api.post('/auth/login',values)
api.defaults.headers.common.Authorization='Bearer '+data.accessToken
return (await api.get('/users/me')).data
}
export function logout(){delete api.defaults.headers.common.Authorization}
export const problem=e=>e.response?.data?.message || 'Unable to reach Connectly. Please try again.'
