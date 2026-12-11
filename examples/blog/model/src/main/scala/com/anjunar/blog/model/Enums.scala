package com.anjunar.blog.model

import com.anjunar.scalaee.reflection.annotation.reflect

/** A post is a draft until it is published; a published post has a publication time. */
@reflect
enum BlogPostStatus:
  case DRAFT, PUBLISHED

/** An administrator edits; a reader has an account and nothing else. */
@reflect
enum AccountRole:
  case ADMIN, READER

/** How a post's content is read: Markdown since the editor (chapter 19), plain text before it. */
@reflect
enum ContentFormat:
  case PLAIN_TEXT, MARKDOWN

/** What a one-time account token proves: a new account's address, or a password reset. */
@reflect
enum TokenPurpose:
  case REGISTER, RESET
