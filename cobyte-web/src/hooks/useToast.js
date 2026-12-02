import { useContext } from 'react';
import { ContextoToast } from '../context/toastContext';

export function useToast() {
  const notificar = useContext(ContextoToast);
  if (!notificar) throw new Error('useToast exige ProvedorToast.');
  return notificar;
}
