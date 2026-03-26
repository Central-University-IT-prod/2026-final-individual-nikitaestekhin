package com.nikshet.ab.auth.component

import com.nikshet.ab.auth.annotation.CurrentUser
import com.nikshet.ab.user.domain.UserData
import org.springframework.core.MethodParameter
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.method.support.ModelAndViewContainer

@Component
class UserArgumentResolver : HandlerMethodArgumentResolver {
    override fun supportsParameter(parameter: MethodParameter): Boolean =
        parameter.parameterType == UserData::class.java &&
            parameter.hasParameterAnnotation(CurrentUser::class.java)

    override fun resolveArgument(
        parameter: MethodParameter,
        mavContainer: ModelAndViewContainer?,
        webRequest: NativeWebRequest,
        binderFactory: WebDataBinderFactory?,
    ): UserData {
        val authentication: Authentication? = SecurityContextHolder.getContext().authentication
        check(authentication != null)
        return extractUser(authentication)
    }

    private fun extractUser(authentication: Authentication): UserData =
        authentication.principal as? UserData
            ?: error("Authentication principal is not of type UserData")
}
