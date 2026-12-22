import api, { downloadBlob, uploadMultipart } from './api';

export const offerService = {
  createCompanyOffer: (payload) =>
    api.post('/offers/company', payload).then((res) => res.data.data),

  getCompanyOffers: (params) =>
    api.get('/offers/company', { params }).then((res) => res.data.data),

  getCompanyOfferById: (offerId) =>
    api.get(`/offers/company/${offerId}`).then((res) => res.data.data),

  updateCompanyOffer: (offerId, payload) =>
    api.put(`/offers/company/${offerId}`, payload).then((res) => res.data.data),

  releaseCompanyOffer: (offerId) =>
    api.patch(`/offers/company/${offerId}/release`).then((res) => res.data.data),

  withdrawCompanyOffer: (offerId, payload) =>
    api
      .patch(`/offers/company/${offerId}/withdraw`, payload || {})
      .then((res) => res.data.data),

  deleteCompanyDraftOffer: (offerId) =>
    api.delete(`/offers/company/${offerId}`).then((res) => res.data),

  uploadCompanyOfferLetter: (offerId, file, config = {}) => {
    const formData = new FormData();
    formData.append('file', file);
    return uploadMultipart(`/offers/company/${offerId}/letter`, formData, {
      ...config,
      method: 'post',
    }).then((res) => res.data.data);
  },

  downloadCompanyOfferLetter: (offerId, config = {}) =>
    downloadBlob(`/offers/company/${offerId}/letter`, config),

  createAdminOffer: (payload) =>
    api.post('/offers', payload).then((res) => res.data.data),

  getAdminOffers: (params) =>
    api.get('/offers', { params }).then((res) => res.data.data),

  getAdminOfferById: (offerId) =>
    api.get(`/offers/${offerId}`).then((res) => res.data.data),

  updateAdminOffer: (offerId, payload) =>
    api.put(`/offers/${offerId}`, payload).then((res) => res.data.data),

  releaseAdminOffer: (offerId) =>
    api.patch(`/offers/${offerId}/release`).then((res) => res.data.data),

  withdrawAdminOffer: (offerId, payload) =>
    api
      .patch(`/offers/${offerId}/withdraw`, payload || {})
      .then((res) => res.data.data),

  deleteAdminDraftOffer: (offerId) =>
    api.delete(`/offers/${offerId}`).then((res) => res.data),

  uploadAdminOfferLetter: (offerId, file, config = {}) => {
    const formData = new FormData();
    formData.append('file', file);
    return uploadMultipart(`/offers/${offerId}/letter`, formData, {
      ...config,
      method: 'post',
    }).then((res) => res.data.data);
  },

  downloadAdminOfferLetter: (offerId, config = {}) =>
    downloadBlob(`/offers/${offerId}/letter`, config),

  getMyOffers: (params) =>
    api.get('/offers/me', { params }).then((res) => res.data.data),

  getMyOfferById: (offerId) =>
    api.get(`/offers/me/${offerId}`).then((res) => res.data.data),

  acceptMyOffer: (offerId, payload) =>
    api
      .patch(`/offers/me/${offerId}/accept`, payload || {})
      .then((res) => res.data.data),

  rejectMyOffer: (offerId, payload) =>
    api
      .patch(`/offers/me/${offerId}/reject`, payload || {})
      .then((res) => res.data.data),

  downloadMyOfferLetter: (offerId, config = {}) =>
    downloadBlob(`/offers/me/${offerId}/letter`, config),
};
