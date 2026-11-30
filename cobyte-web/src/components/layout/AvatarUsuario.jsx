import { useEffect, useState } from 'react';
import { carregarFotoPerfil } from '../../utils/fotoPerfil';
import api from '../../services/api';
import { useAutenticacao } from '../../hooks/useAuth';
export default function AvatarUsuario({ user, grande = false }) {
  const { usuario } = useAutenticacao();
  const [imagem, setImagem] = useState(null);
  const [falha, setFalha] = useState('');
  // Apenas rotas locais de foto recebem o token; URLs externas nunca são consultadas.
  const rota = /^\/api\/usuarios\/\d+\/foto(?:\?v=[a-zA-Z0-9-]+)?$/.test(user?.fotoPerfil || '') ? user.fotoPerfil : '';
  const donoId = rota.split('/')[3];
  const permitido = Boolean(usuario?.id && (['SUPORTE', 'ADMIN'].includes(usuario.perfil) || String(usuario.id) === donoId));
  const chave = permitido ? `${usuario.id}:${usuario.perfil}:${rota}` : '';
  useEffect(() => {
    if (!chave || !rota) return;
    const controller = new AbortController();
    let ativo = true;
    let objetoUrl;
    carregarFotoPerfil(api, rota, controller.signal).then(blob => {
      if (!ativo) return;
      objetoUrl = URL.createObjectURL(blob);
      setImagem({ chave, url: objetoUrl });
    }).catch(() => { /* Sem foto ou sem acesso: mantém as iniciais. */ });
    return () => {
      ativo = false;
      controller.abort();
      if (objetoUrl) URL.revokeObjectURL(objetoUrl);
    };
  }, [chave, rota]);
  const url = imagem?.chave === chave ? imagem.url : '';
  const iniciais = (user?.nome || user?.name || 'Usuário').split(/\s+/).slice(0, 2).map(p => p[0]).join('').toUpperCase();
  return <span className={'avatar' + (grande ? ' avatar-large' : '')} style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', textAlign: 'center', flexShrink: 0 }}>
    {url && falha !== url ? <img src={url} alt="" onError={() => setFalha(url)} style={{ width: '100%', height: '100%', objectFit: 'cover', borderRadius: '50%' }} /> : iniciais}
  </span>;
}
